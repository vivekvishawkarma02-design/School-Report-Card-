# Driver Linking Flow — End-to-End Operation Map & Contract (`TASK M10`)

This document maps every Firestore operation in the **Driver Linking Flow** across the **Main School App** (`School Report Card`) and the future read-only **Transport (Driver) App** (`DRIVER_DATA_CONTRACT_V1.md`). All paths live under `/organisations/{orgId}/` plus the collection-group query `/{path=**}/busSummaries/{busKey}`.

---

## 1. Driver Identity & Isolation Model

- **Identity = Firebase Auth UID (Google Sign-In)**: Identical to the Parent App (`PARENT_LINKING_FLOW.md`). Anonymous auth is never used. Drivers are **not** organisation `members` and must **not** appear in `members/{uid}`.
- **Zero-Leak Isolation**: Linking to a bus grants a driver UID read-only access **strictly** to `busSummaries/{busKey}` docs where `request.auth.uid in resource.data.driverUids && resource.data.status == "ACTIVE"`. A driver UID has **zero** access to `students`, `teachers`, `staffSalaryProfiles`, `feeReceipts`, `childSummaries`, `parentLinkCodes`, `transportRoutes`, `transportVehicleDocuments`, or other buses' `busSummaries`.
- **Link Code Parameters**:
  - Collection: `organisations/{orgId}/driverLinkCodes/{CODE}`
  - Code alphabet: `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (6–8 chars; Main App creates 8-char uppercase Crockford codes).
  - Share token: `<orgId>~<CODE>` (shared via WhatsApp/text **without** any student names, phone numbers, or licence numbers).
  - Limits: `maxUses = 1` (single-use), `expiresAtMs <= createdAtMs + 7 days`, max `2` linked driver UIDs per bus (`MAX_DRIVERS_PER_BUS = 2`).

---

## 2. End-to-End Firestore Operation Map

### 2.1 Main School App Operations (`DriverLinkRepository`, `BusSummaryPublisher`, `TransportRoutesTab`)

| # | Flow Step | Actor / Role | Operation | Exact Path | Payload / Constraints | Rule Allowing It (`firestore.rules`) |
|---|---|---|---|---|---|---|
| **D-1a** | Open Transport card → tap **"ड्राइवर लिंक / Driver link"** (`BusDriverLinkDialog`): load bus summary status | Active school member with `students`/`studentRegister`/`settings`/`transport` view | `get` | `/organisations/{orgId}/busSummaries/{busKey}` | Single-doc `get()` | `match /busSummaries/{I}` → `allow get: if F() ? (h3(O, 'transport', 'settings') \|\| u5(O, 'students', 'studentRegister')) : (I3(E()) \|\| I5(O, J()))` |
| **D-1b** | Load active single-use codes for bus | Owner, or active member in bus's school with `EDIT` on `transport` or `settings` (`DriverBridgeAccessPolicy.canManageDriverLinks`) | `list` | `/organisations/{orgId}/driverLinkCodes` | `.whereEqualTo("busKey", busKey)` (filtered client-side for `!revoked && usesLeft > 0 && expiresAtMs > nowMs`) | `match /driverLinkCodes/{I}` → `allow list: if u5(O, 'transport', 'settings')` (edit-only; view-only staff denied) |
| **D-2a** | Generate driver link code (bootstrap if `busSummaries/{busKey}` missing) | Owner, or active member in bus's school with `EDIT` on `transport` or `settings` | `create` (`set`) | `/organisations/{orgId}/busSummaries/{busKey}` | 14 required top-level keys (`driverUids = []`), optional `vehicleChecks` | `allow create: if B(I) && I0(A(), O, I) && c6(A().driverUids.size()) && I4(O, V())` |
| **D-2b** | Generate driver link code (create single-use 7-day code) | Owner, or active member in bus's school with `EDIT` on `transport` or `settings` | `create` (`set`) | `/organisations/{orgId}/driverLinkCodes/{CODE}` | Exact 10 keys: `code`, `orgId`, `schoolId`, `busKey`, `expiresAtMs` (`<= +7d`), `usesLeft = 1`, `maxUses = 1`, `revoked = false`, `createdBy = me()`, `createdAtMs` | `allow create: if B(I) && f9(O, 'settings', 'transport', V()) && F8(A(), O, I, 'busKey', 1)` |
| **D-3** | Revoke active driver link code | Owner, or active member in code's school with `EDIT` on `transport` or `settings` | `update` | `/organisations/{orgId}/driverLinkCodes/{CODE}` | Exact 2 changed keys: `revoked = true`, `usesLeft = 0` | `allow update: if B(I) && f9(O, 'settings', 'transport', J()) && I6()` |
| **D-4** | Remove/revoke linked driver UID from bus | Owner, or active member in bus's school with `EDIT` on `transport` or `settings` | `update` | `/organisations/{orgId}/busSummaries/{busKey}` | Exact 2 changed keys: `driverUids` (subset, `<= 2`), `updatedAtMs` | `match /busSummaries/{I}` → `allow update: if I1(O, I)` (`I7(c, d, 'driverUids', 2) && f9(a, 'settings', 'transport', d.schoolId)`) |
| **D-5** | Publish / sync bus summary (manual sync or debounced trigger) | Owner, or active school-scoped member with `EDIT` on `settings`, `transport`, `students`, or `studentRegister` (`I4`) | `create` or `update` (preserving `driverUids` & `lastLinkCode`) | `/organisations/{orgId}/busSummaries/{busKey}` | `WriteBatch` `SetOptions.mergeFields(...)` across content keys + `FieldValue.delete()` on absent `vehicleChecks` | `allow create: if B(I) && I0(...) && I4(...)` or `allow update: if I1(O, I)` (`c.schoolId == d.schoolId && e == f && I4(a, c.schoolId) && I0(c, a, b)`) |

### 2.2 Future Transport (Driver) App Operations

| # | Flow Step | Actor / Role | Operation | Exact Path | Constraints / Rules |
|---|---|---|---|---|---|
| **T-1** | Look up driver code before redeeming | Any signed-in Firebase user (`me() != null`) | `get` | `/organisations/{orgId}/driverLinkCodes/{CODE}` | `allow get: if B(I)` (`list` is **DENIED** to non-staff) |
| **T-2a** | Redeem link code (**Atomic `WriteBatch` op 1/2**) | Signed-in Driver (`uid`) | `update` | `/organisations/{orgId}/driverLinkCodes/{CODE}` | Only `['usesLeft']` changes (`usesLeft - 1 == 0`); verified via `H9(O, 'busSummaries', 'busKey', 'driverUids')` checking `getAfter(busSummaries/{busKey}).data.driverUids` includes `me()` |
| **T-2b** | Claim driver slot (**Atomic `WriteBatch` op 2/2**) | Signed-in Driver (`uid`) | `update` | `/organisations/{orgId}/busSummaries/{busKey}` | Bus must be `ACTIVE`, `< 2` drivers (`driverUids.size() <= 2`), only `['driverUids', 'lastLinkCode', 'updatedAtMs']` change (`arrayUnion(uid)`); verified via `G0(..., 2, 'driverLinkCodes', 'busKey')` + `F9` (`getAfter(code).usesLeft == old.usesLeft - 1`) |
| **T-3a** | Read linked bus summary directly | Linked Driver (`uid in driverUids && status == "ACTIVE"`) | `get` | `/organisations/{orgId}/busSummaries/{busKey}` | `I3(E())`: `isAuth() && me() in resource.data.driverUids && resource.data.status == 'ACTIVE'` |
| **T-3b** | Discover all linked buses across organisations | Linked Driver (`uid`) | `list` (collection-group query) | `/{P=**}/busSummaries/{busKey}` | `db.collectionGroup("busSummaries").whereArrayContains("driverUids", driverUid).whereEqualTo("status", "ACTIVE")` — requires the `fieldOverrides` index in `firestore.indexes.json` (`busSummaries.driverUids` `COLLECTION` + `COLLECTION_GROUP` `CONTAINS`) |
| **T-4** | Driver self-unlink ("बस से अनलिंक करें / Unlink myself") | Linked Driver (`uid in driverUids`) | `update` | `/organisations/{orgId}/busSummaries/{busKey}` | `G1('driverUids')`: only `['driverUids', 'updatedAtMs']` change via `FieldValue.arrayRemove(uid)` |

---

## 3. Atomic Driver App Code Redemption (`WriteBatch`) & Collection-Group Query

```kotlin
// 1. Parse "<orgId>~<CODE>" token
val (orgId, code) = DriverLinkCodeEngine.parseLinkToken(rawToken)
    ?: error("INVALID_TOKEN")

val codeRef = db.collection("organisations").document(orgId)
    .collection("driverLinkCodes").document(code)
val codeSnap = codeRef.get().await() // single-doc GET; LIST is denied
val busKey = codeSnap.getString("busKey") ?: error("MISSING_BUS_KEY")
val usesLeft = (codeSnap.getLong("usesLeft") ?: 0L).toInt()

val busSummaryRef = db.collection("organisations").document(orgId)
    .collection("busSummaries").document(busKey)

// 2. Commit single atomic WriteBatch (rules check both docs mutually via getAfter)
db.batch().apply {
    update(codeRef, mapOf("usesLeft" to (usesLeft - 1)))
    update(
        busSummaryRef,
        mapOf(
            "driverUids" to FieldValue.arrayUnion(driverUid),
            "lastLinkCode" to code,
            "updatedAtMs" to System.currentTimeMillis()
        )
    )
}.commit().await()

// 3. Stream assigned active buses (1 listener / query in future Transport app)
db.collectionGroup("busSummaries")
    .whereArrayContains("driverUids", driverUid)
    .whereEqualTo("status", "ACTIVE")
```

---

## 4. M11 Live Bus Operation Map (`busViewers` + `busLive`)

| # | Flow Step | Actor / Role | Operation | Exact Path | Constraints / Rule |
|---|---|---|---|---|---|
| **M11-1** | Publish/refresh guardian allowlist | Staff with `settings`/`transport`/`students`/`studentRegister` edit (`J2`) | `set` (`WriteBatch`, debounced `1,500 ms` or immediate on leave/archive/erasure/unlink) | `/organisations/{orgId}/busViewers/{busKey}` | Up to `240` active linked guardian UIDs + `truncated`; zero PII (`J0`) |
| **M11-2** | Inspect `busViewers` health or fetch missing guardian UIDs | Staff with `transport`/`settings`/`students`/`studentRegister` read (`J1`) | Single `get` / chunked `whereIn(documentId(), ...)` (`<= 10`) | `busViewers/{busKey}`, `childSummaries` | Point-get & documentId `in` only — **zero new indexes** |
| **M11-3** | Check Live Bus (on-demand) | Staff (`J8`) or linked Driver (`J7`) or authorized Guardian (`J3`) | Single `get()` (never persistent listener in Main App) | `/organisations/{orgId}/busLive/{busKey}` | Guardians verified via `1` `get` on `busViewers/{busKey}` (`J3`) |
| **M11-4** | Driver Start / Ping / End trip | Linked Driver (`me() in busSummaries.driverUids`) on `ACTIVE` bus | `create` / `update` (`J6`) | `/organisations/{orgId}/busLive/{busKey}` | Location fields valid on `RUNNING`; stripped to 10 keys on `ENDED` |
| **M11-5** | End stuck trip (staff override) | Owner or bus-school `settings`/`transport` edit (`J9`) | `delete` + `auditLog` (`targetType = 'busLive'`) | `/organisations/{orgId}/busLive/{busKey}` | Requires explicit UI confirmation dialog |

---

## 5. M13 Membership-Gated Onboarding & Removal Flow

Starting in **M13**, Drivers and Helpers are first-class members inside the **existing** `organisations/{orgId}/members/{uid}` collection (no separate role system):

1. **Join Request or Invite Code:** Driver/Helper requests to join the school using `@orgCode` (with `requestedRole = "DRIVER"` or `"HELPER"`, or legacy `"OTHER"`), or redeems an Owner-created `DRIVER`/`HELPER` invite code.
2. **Owner Approval (`MembersScreen`):** Owner approves the request as **Driver (`DRIVER`)** or **Helper (`HELPER`)**. Permissions are automatically locked to **all-`NONE`** (`allSchools = false`, `schools = []`), with a clear note that `DRIVER`/`HELPER` can only use the **School Transport** app.
3. **Link Bus (`driverLinkCodes`):** Owner or `transport: edit` staff generates a single-use 7-day `driverLinkCode`. The active `DRIVER`/`HELPER` redeems the atomic 2-doc batch (`I8`/`I9` verify `members/{uid}.status == 'active' && role in ['DRIVER', 'HELPER']`).
4. **Query Assigned Buses:**
   - Preferred: `db.collection("organisations/$orgId/busSummaries").whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")` (uses path-scoped `I8(O)`).
   - Collection group: `db.collectionGroup("busSummaries").whereEqualTo("orgId", orgId).whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")` (requires `orgId` filter so `I3(E())` can statically verify `members/{uid}`).
5. **Removal vs Self-Unlink:**
   - If the Owner removes a Driver/Helper (`status = "removed"` or deleted), **every** Transport read/write (`busSummaries`, `driverLinkCodes` redeem, `busLive`, `childBusStatus`, `busTrips`) is immediately **DENIED** by rules — even before removing them from `busSummaries.driverUids`.
   - Self-unlink (`G1('driverUids')`) remains allowed so the Transport app can still clean up its stale UID slot cleanly.
   - If a `DRIVER`/`HELPER` opens the main School Report Card app, `TransportOnlyAppGuardScreen` blocks entry before any school Firestore listeners start.


