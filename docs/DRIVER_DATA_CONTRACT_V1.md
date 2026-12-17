# Driver Data Contract v1 (`busSummaries`, `driverLinkCodes`, `busViewers`, `busLive`, `childBusStatus` & `busTrips`)

> **Status:** Active (Main App Staff-Side Writer + Live Bus, Boarding & Trip Backend — TASK M10–M14, M17 & **v1.1 Transition via TASK D7a**)
> **v1.1 Transition Spec:** See `docs/BUS_CONTRACT_V1_1.md` and `docs/FOLLOWUP_T9_AND_PBUS.md` for backward-compatible D7a extensions (`{childKey}_{yyyyMMdd}_{M|E}`, helper co-marking, `childKeys <= 120`, `busTrips` counts `<= 120`, and `busLive.statusCode`/`statusNoteCode`).
> **Privacy & Non-Goals:** No GPS coordinate history is stored (`busLive/{busKey}` holds one overwritten current-trip document per bus; `busTrips` stores stop timestamps and counts ONLY — zero `lat`/`lng`), no Cloud Functions (Blaze disabled), and **zero breaking changes** to existing `childSummaries` / `parentLinkCodes`.

---

## 1. Document Paths & Database

- **Bus Summary Document:**
  `organisations/{orgId}/busSummaries/{busKey}`
  - `busKey` = stable Firestore transport route/bus document ID (`transportRoutes/{busKey}`).
  - One summary document per bus/route record (`routes` can hold up to 2 shift plans — e.g. `MORNING` and `EVENING` — mapped to that bus).
- **Driver Link Code Document:**
  `organisations/{orgId}/driverLinkCodes/{CODE}`
  - `CODE` = 6–8 ambiguity-free uppercase Crockford Base32 characters (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`; Main App generates 8 chars).
  - Shared join token format: `<orgId>~<CODE>` (identical parser shape to Parent App tokens).

---

## 2. Exact `busSummaries/{busKey}` Schema (`schemaVersion = 1`)

### 2.1 Top-Level Fields (Strict 14 Required + 2 Optional Allow-List)

| Field | Type | Required | Constraints / Notes |
|---|---|---|---|
| `schemaVersion` | `Int` | Yes | Must be `1` |
| `orgId` | `String` | Yes | Matches path `{orgId}` |
| `schoolId` | `String` | Yes | Stable school Firestore docId (`schools/{schoolId}`) |
| `schoolDisplayName` | `String` | Yes | Full school display name (`1..120` chars) |
| `busKey` | `String` | Yes | Matches path `{busKey}` |
| `busName` | `String` | Yes | Route/bus display name (`1..80` chars) |
| `busNumber` | `String` | Yes | Vehicle registration / bus number (`0..40` chars, PII-sanitized) |
| `driverUids` | `List<String>` | Yes | Linked Firebase Auth UIDs (`0..2` max). Must be `[]` on initial create; preserved across staff merge updates; updated only by atomic code redemption, driver self-unlink, or school revoke. |
| `status` | `String` | Yes | `"ACTIVE"` or `"INACTIVE"` (only `"ACTIVE"` summaries are readable by linked drivers) |
| `updatedAtMs` | `Long` | Yes | Epoch ms (`1577836800000 .. request.time + 5 min`) |
| `publishedAtMs` | `Long` | Yes | Epoch ms (`1577836800000 .. request.time + 5 min`); excluded from `summaryHash` |
| `summaryHash` | `String` | Yes | SHA-256 hex digest (`16..128` chars) over normalized content (`schoolId`, `schoolDisplayName`, `busKey`, `busName`, `busNumber`, `status`, `routes`, `vehicleChecks`, `truncated`; excludes `updatedAtMs`, `publishedAtMs`, `driverUids`, `lastLinkCode`, `summaryHash`) |
| `truncated` | `Boolean` | Yes | `true` if photos/students/stops were trimmed to stay under `90,000` UTF-8 bytes |
| `routes` | `List<Map>` | Yes | Up to **2** route-shift entries (`MAX_ROUTES_PER_BUS = 2`) |
| `vehicleChecks` | `Map` | No | Optional vehicle document **expiry dates only** (`insuranceExpiry`, `fitnessExpiry`, `pucExpiry`, `permitExpiry` in ISO `yyyy-MM-dd`). Omitted when none present and cleared via `FieldValue.delete()` on update. |
| `lastLinkCode` | `String` | No | Optional `6..8`-char code written solely during atomic driver self-link redemption; preserved on merge writes. |
| `childKeys` | `List<String>` | No *(published by M12; raised in D7a)* | Optional sorted unique list of `ACTIVE` assigned student doc IDs on this bus (`<= 120` entries in D7a, raised from `60`; each `1..64` chars). Used by `firestore.rules` (`childBusStatus/{I}`) to authorize driver boarding marks in 1 `get()`. Included in `summaryHash` and republished **immediately** (no debounce) when a student leaves, is archived, or is erased. |
| `childKeysTruncated` | `Boolean` | No | Optional (`true` only when active assigned student count exceeds `120`; omitted & cleared via `FieldValue.delete()` when `<= 120`). |
| `vehicleClass` | `String` | No *(M14 all-or-none 8-field plan block)* | `"BUS"` or `"VAN"`. Present together with all 7 plan fields below, or all 8 omitted for legacy docs (`M0`). |
| `planTier` | `String` | No *(M14)* | `"PAID"`, `"FREE"`, or `"OVER_LIMIT"`. Included in `summaryHash`. |
| `gpsAllowed` | `Boolean` | No *(M14)* | Must be `true` iff `planTier == "PAID"`, else `false`. Included in `summaryHash`. |
| `adsRequired` | `Boolean` | No *(M14)* | Must be `false` iff `planTier == "PAID"`, else `true`. Included in `summaryHash`. |
| `planValidUntilMs` | `Long` | No *(M14)* | Epoch ms `> 0` when `planTier == "PAID"`; strictly `0` when `FREE` or `OVER_LIMIT`. Included in `summaryHash`. |
| `planGraceUntilMs` | `Long` | No *(M14)* | Epoch ms `>= planValidUntilMs` when `PAID`; strictly `0` when `FREE` or `OVER_LIMIT`. Included in `summaryHash`. |
| `planMessageCode` | `String` | No *(M14)* | `""`, `"NOT_IN_PLAN"`, or `"PLAN_EXPIRED"`. Included in `summaryHash`. |
| `planPublishedAtMs` | `Long` | No *(M14)* | Epoch ms (`1577836800000 .. request.time + 5 min`); **excluded** from `summaryHash` to prevent churn. |

### 2.2 Nested Structures & Hard Caps

- **`routes`** (`0..2` entries per bus summary):
  - `routeName`: `String` (`1..80` chars)
  - `shift`: `"MORNING" | "EVENING" | "BOTH"`
  - `stops`: `List<Map>` (bus-wide total across all routes **≤ 40 stops**, `MAX_STOPS_PER_BUS = 40`)
- **`stops[]`**:
  - `order`: `Int` (1-based stop sequence in exact route stop order)
  - `stopName`: `String` (`1..80` chars)
  - `plannedTime`: `String` (`HH:mm` normalized when parsable, else `""`)
  - `lat`: `Double?` (optional M11 latitude in `[-90.0, 90.0]`; omitted unless **both** `lat` and `lng` are finite & valid)
  - `lng`: `Double?` (optional M11 longitude in `[-180.0, 180.0]`; rules enforce `('lat' in stop) == ('lng' in stop)`)
  - `students`: `List<Map>` (bus-wide total across all stops/routes **≤ 60 students**, `MAX_STUDENTS_PER_BUS = 60`)
- **`stops[].students[]`** (assigned **active** transport students only):
  - `childKey`: `String` (`student.id`)
  - `childName`: `String` (`1..80` chars)
  - `className`: `String` (`0..40` chars)
  - `section`: `String` (`0..16` chars)
  - `rollNo`: `Int` (`>= 0`)
  - `photoUrl`: `String?` (optional hosted `https://` URL `<= 512` chars; omitted when empty, non-HTTPS, or DPDP photo consent is withdrawn)
  - `guardianCount`: `Int` (`0..2` / count of registered parent slots — **never** guardian names or phones)
- **`vehicleChecks`** (optional, max 4 keys):
  - `insuranceExpiry?`, `fitnessExpiry?`, `pucExpiry?`, `permitExpiry?` — ISO `yyyy-MM-dd` dates only. Document numbers, policy IDs, issuing offices, staff notes, and attachments are **never** included.

### 2.3 Active-Only Student Filtering & Privacy Guarantees

1. **Active students only**: Students with `status != ACTIVE` (including `LEFT`, `ARCHIVED`, `DROPPED`, or with an active `ISSUED` Transfer Certificate) are excluded immediately on build and upon any student leave / archive / TC / restore mutation.
2. **Photo consent respect**: `DriverBridgeViewModelExtensions` checks `state.isStudentPhotoConsentWithdrawn(studentId, schoolId)` before passing student photos into `BusSummaryEngine`.
3. **Grapheme-safe Unicode truncation**: All text fields use `ChildSummarySanitizer.safeTruncate` so Devanagari/Hindi matras and emojis never split mid-grapheme or leave dangling surrogates.
4. **Progressive byte-budget trimming (`< 90,000` UTF-8 bytes)**:
   - Step 1: Strip `photoUrl` from student entries.
   - Step 2: Drop trailing student entries from stops (and set `truncated = true`).
   - Step 3: Drop trailing empty/excess stops (and set `truncated = true`).
5. **Strictly forbidden keys** (rejected at any nesting depth by `BusSummaryLocalSchemaValidator`):
   `phone`, `mobile`, `secondMobile`, `driverPhone`, `conductorPhone`, `guardianPhone`, `guardianMobile`, `guardianName`, `fatherName`, `motherName`, `address`, `aadhaar`, `aadhaarLast4`, `pan`, `driverLicenceNo`, `licenceNo`, `licenseNo`, `documentNumber`, `photoBase64`, `fees`, `totalDue`, `marks`, `results`, `attendance`, `remarks`, `salary`, `staffPhone`, `priceRs`, `busSlotPriceRs`, `vanSlotPriceRs`, `monthlyPriceRs`, `totalPriceRs`, `estimatedPriceRs`, `contactPhone`. *(See `docs/TRANSPORT_PLAN.md` for full M14 entitlement rules.)*

---

## 3. Sample `busSummaries/{busKey}` JSON Document

*(Validated in `tests/fixtures/driver-link/busSummary_minimal.json` and `BusSummaryM10Test.kt`)*

```json
{
  "schemaVersion": 1,
  "orgId": "org_1",
  "schoolId": "sch_1",
  "schoolDisplayName": "Sunrise Public School",
  "busKey": "bus_01",
  "busName": "Bus 01 — Sector 14",
  "busNumber": "RJ14 AB 1234",
  "driverUids": ["driver_uid_01"],
  "lastLinkCode": "A9B3C7D2",
  "status": "ACTIVE",
  "updatedAtMs": 1796800000000,
  "publishedAtMs": 1796800000000,
  "summaryHash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "truncated": false,
  "vehicleChecks": {
    "insuranceExpiry": "2027-03-31",
    "fitnessExpiry": "2027-06-30"
  },
  "routes": [
    {
      "routeName": "Bus 01 — Sector 14",
      "shift": "MORNING",
      "stops": [
        {
          "order": 1,
          "stopName": "Sector 14 Gate",
          "plannedTime": "07:15",
          "students": [
            {
              "childKey": "stu_01",
              "childName": "Aarav Sharma",
              "className": "5",
              "section": "A",
              "rollNo": 12,
              "guardianCount": 1
            }
          ]
        }
      ]
    }
  ]
}
```

---

## 4. `organisations/{orgId}/busViewers/{busKey}` Schema (M11 Allowlist)

Maintained exclusively by Main App school staff (`BusViewerEngine` / `BusViewerPublisher`) so `busLive/{busKey}` reads by linked parents take **exactly 1 `get()`** inside Firestore security rules without exposing guardian lists to drivers or other parents.

- **Document Path:** `organisations/{orgId}/busViewers/{busKey}` (`tests/fixtures/driver-link/busViewers_valid.json`)
- **Fields (5 required + 1 optional):**
  - `schemaVersion`: `1` (`Int`)
  - `orgId`: `String` (matches `{orgId}`)
  - `busKey`: `String` (matches `{busKey}`)
  - `guardianUids`: `List<String>` (`<= 240` distinct UIDs; sorted deterministically; derived solely from `ACTIVE` assigned students whose `childSummaries/{childKey}` currently has linked guardians — **never** `LEFT`/`ARCHIVED`/TC/erased students or unlinked parents)
  - `truncated`: `Boolean?` (optional; `true` when deduplicated guardian count exceeds `240`)
  - `updatedAtMs`: `Long` (epoch ms `1577836800000 .. request.time + 5 min`)
- **Access Control:** Staff-only (`J1`/`J2`) read/write/delete (plus Owner/teardown `c4`); **zero** parent or driver read/write access (zero PII: UIDs only).

---

## 5. `organisations/{orgId}/busLive/{busKey}` Schema (M11 Live Telemetry)

One document per bus, written by the linked Driver App (T2/T3) and read on-demand by authorized guardians (`me() in get(busViewers/{busKey}).data.guardianUids`), the linked driver (`me() in get(busSummaries/{busKey}).data.driverUids`), or school staff (`J8`), and deletable by authorized school staff (**"End stuck trip"**) or org teardown (`c4`).

### 5.1 Fields
| Field | Type | When Present | Constraints (`J4` / `J5`) |
|---|---|---|---|
| `schemaVersion` | `Int` | Always | Must be `1` |
| `orgId` | `String` | Always | Matches `{orgId}` |
| `busKey` | `String` | Always | Matches `{busKey}` |
| `driverUid` | `String` | Always | Must equal `request.auth.uid` (`G(a.driverUid)`) |
| `tripId` | `String` | Always | Exact `12`-char ID (`H(a.tripId, 12, 12)`) |
| `shift` | `String` | Always | `"MORNING" \| "EVENING" \| "BOTH"` |
| `status` | `String` | Always | `"RUNNING"` or `"ENDED"` |
| `startedAtMs` | `Long` | Always | `[1577836800000, request.time + 10 min]` and `<= updatedAtMs` |
| `updatedAtMs` | `Long` | Always | Within `[request.time - 10 min, request.time + 10 min]` |
| `serverTime` | `Timestamp` | Always | Must equal `request.time` (`FieldValue.serverTimestamp()`) |
| `lat` | `Double` | `RUNNING` only | `[-90.0, 90.0]` (**stripped** on `ENDED`) |
| `lng` | `Double` | `RUNNING` only | `[-180.0, 180.0]` (**stripped** on `ENDED`) |
| `accuracyM` | `Int` | `RUNNING` only | `0..1000` metres (**stripped** on `ENDED`) |
| `speedKmh` | `Int` | Optional (`RUNNING`) | `0..150` km/h |
| `headingDeg` | `Int` | Optional (`RUNNING`) | `0..359` deg |
| `nextStopOrder` | `Int` | Optional (`RUNNING`) | `0..100` |
| `atStop` | `Boolean` | Optional (`RUNNING`) | Bool |
| `statusCode` | `String` | Optional (`D7a`) | `"RUNNING" \| "DELAYED" \| "BREAKDOWN" \| "ARRIVED"` when `status == "RUNNING"`; `"ENDED"` when `status == "ENDED"` |
| `statusNoteCode` | `String` | Optional (`RUNNING` only, `D7a`) | `"TRAFFIC" \| "TYRE" \| "ENGINE" \| "OTHER"` (must be cleared/omitted on `ENDED`) |

### 5.2 Driver State Machine (`J6`)
1. **START (`create`, or `update` after `ENDED` / new `tripId` with `startedAtMs > prev.startedAtMs`)**: Caller must be an active linked `DRIVER`/`HELPER` on `ACTIVE` `busSummaries/{busKey}`, `status == "RUNNING"`, valid `lat`/`lng`/`accuracyM` (`J5`), and optional `statusCode` (`RUNNING | DELAYED | BREAKDOWN | ARRIVED`) / `statusNoteCode`.
2. **PING (`update` while `RUNNING` & same `tripId`)**: Only `lat`, `lng`, `accuracyM`, optional telemetry, `statusCode`, `statusNoteCode`, `updatedAtMs` (monotonic `>= prev.updatedAtMs`), and `serverTime` may change; `busSummaries/{busKey}` must remain `ACTIVE`.
3. **END (`update` from `RUNNING` or `ENDED` -> `ENDED`)**: Driver preserves immutable `driverUid`, `orgId`, `busKey`, `tripId`, `shift`, `startedAtMs` (`updatedAtMs >= prev.updatedAtMs`) and sets either exact **10 keys** (v1) OR **11 keys** including `statusCode == "ENDED"` (v1.1) — clearing `lat`/`lng`/`accuracyM`/telemetry/`statusNoteCode` (`tests/fixtures/driver-link/busLive_ended.json`).
4. **STUCK TRIP CLEANUP (Staff Delete)**: Authorized school staff (`J9`: `settings`/`transport` edit for the bus's school or Owner) may delete `busLive/{busKey}` with an `auditLog` entry (`targetType = "busLive"`).

---

## 6. `organisations/{orgId}/childBusStatus/{docId}` Schema (M12 + D7a v1.1)

One document per active bus child per IST service date (`yyyyMMdd`) or per `(child, date, shift)` in v1.1 (`_M`/`_E`). Written by the linked active `DRIVER` or `HELPER` crew (`T3`/`T9`) during an active bus trip, read by the child's linked guardian(s), the linked bus crew (single-doc or bus+date list), and authorized school staff. **Zero PII** (opaque `childKey` + stop order + timestamps only — never student names, phone numbers, or GPS coordinates).

### 6.1 Document ID & Fields (12 Required + 5 Optional Keys — `K0`)
- **Document ID (dual transition support):**
  - Legacy v1: `{childKey}_{yyyyMMdd}` (`MORNING` or `EVENING`).
  - v1.1 (D7a): `{childKey}_{yyyyMMdd}_M` (requires `shift == "MORNING"`) or `{childKey}_{yyyyMMdd}_E` (requires `shift == "EVENING"`), where `date` is ISO `yyyy-MM-dd` within `±1` day of `request.time + 5h30m` IST.
- **Fields (`K0`):**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `schemaVersion` | `Int` | Yes | Must be `1` |
| `orgId` | `String` | Yes | Matches path `{orgId}` |
| `childKey` | `String` | Yes | `1..64` chars; matches doc ID prefix and must be in `busSummaries/{busKey}.childKeys` on create |
| `busKey` | `String` | Yes | `1..64` chars; `busSummaries/{busKey}` must exist, be `ACTIVE`, list `me()` in `driverUids` |
| `date` | `String` | Yes | Strict ISO `yyyy-MM-dd`; on create must be within `±1` calendar day of IST today (`K1`/`K3`) |
| `shift` | `String` | Yes | `"MORNING" \| "EVENING"` (must match `_M`/`_E` suffix if present) |
| `tripId` | `String` | Yes | Exact `12`-char ID |
| `driverUid` | `String` | Yes | Must equal `request.auth.uid` **on create**; remains immutable ("marked by") on subsequent crew co-updates |
| `status` | `String` | Yes | `"BOARDED" \| "DROPPED" \| "ABSENT" \| "NOT_BOARDED"` (create allows `BOARDED`, `ABSENT`, `NOT_BOARDED`) |
| `updatedAtMs` | `Long` | Yes | Epoch ms `[1577836800000, request.time + 10m]` |
| `serverTime` | `Timestamp` | Yes | Must equal `request.time` (`FieldValue.serverTimestamp()`) |
| `expireAtMs` | `Long` | Yes | Epoch ms strictly in `(updatedAtMs, updatedAtMs + 10 days]` (driver sets `updatedAtMs + 8 days`) |
| `boardedAtMs` | `Long` | Optional | Epoch ms `>= 0` |
| `boardedStopOrder` | `Int` | Optional | `0..100` |
| `droppedAtMs` | `Long` | Optional | Epoch ms `>= 0` |
| `droppedStopOrder` | `Int` | Optional | `0..100` |

### 6.2 State Transitions & Crew Co-Marking (`K3` / `K4`)
- **Create:** `driverUid == request.auth.uid`, caller is linked active `DRIVER`/`HELPER` on `ACTIVE` `busSummaries/{busKey}`, initial `status` in `['BOARDED', 'ABSENT', 'NOT_BOARDED']` (cannot create directly as `DROPPED`), `childKey in busSummaries/{busKey}.childKeys`, `date` within IST `±1` day.
- **Update (strictly 7 mutable keys only: `status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`):**
  - `schemaVersion`, `orgId`, `childKey`, `busKey`, `date`, `shift`, `tripId`, `driverUid`, and `expireAtMs`/`expireAt` are **immutable**.
  - Allowed transitions (`K4`):
    - Idempotent same-status re-send (`pv == nx`)
    - `NOT_BOARDED | ABSENT -> BOARDED | ABSENT | NOT_BOARDED` *(cannot jump straight to `DROPPED`)*
    - `BOARDED -> DROPPED | ABSENT | NOT_BOARDED`
    - `DROPPED -> BOARDED` *(driver/helper undo of accidental drop tap; `DROPPED -> ABSENT` and `DROPPED -> NOT_BOARDED` are **DENIED**)*
  - **Co-marking (D7a `O2`):** Any active `DRIVER` or `HELPER` currently listed in the `ACTIVE` `busSummaries/{busKey}.driverUids` may update the document (keeping original `driverUid` intact). Unlinked or other-bus crew remain **DENIED**.

### 6.3 Read Contract (Including Parent Single-`get` "No Document = Waiting")
- **Parent / Guardian (`get` only; `list` DENIED):**
  - Linked guardian performs point `get()` on `{childKey}_{yyyyMMdd}_M` / `{childKey}_{yyyyMMdd}_E` (or legacy `{childKey}_{yyyyMMdd}`).
  - **Existing doc:** allowed iff `me()` is in `childSummaries/{childKey}.guardianUids` (`K5`).
  - **Missing doc (`resource == null`):** rules parse `childKey = docId[0 : docId.size() - 9]` for `^.+_[0-9]{8}$` OR `docId[0 : docId.size() - 11]` for `^.+_[0-9]{8}_[ME]$` and authorize via `K5(orgId, childKey)` (**1 `get()`**). The Parent app receives `exists == false` and displays **"Waiting for bus / बस की प्रतीक्षा"** cleanly without permission errors. Non-guardians / guardians of another child receive `PERMISSION_DENIED`.
- **Linked Driver (`get` and `list`):** Allowed for `busKey` where `me() in busSummaries/{busKey}.driverUids` and bus is `ACTIVE` (`K2`). Driver app queries `.whereEqualTo("busKey", busKey).whereEqualTo("date", todayIso)`.
- **School Staff (`get` and `list`):** Allowed for active org members with `transport` view, `settings` view, `students` edit, or `studentRegister` edit in the bus's school (or Owner) (`K6`).
- **Delete:** Denied to all clients while the organisation exists; permitted only during full Owner organisation teardown (`u(O)`).

---

## 7. `organisations/{orgId}/busTrips/{busKey}_{tripId}` Schema (M12 Trip History Summary)

One summary document per finished bus trip, written once when the driver ends a trip (`tests/fixtures/driver-link/busTrip_valid.json`). Contains counts and stop timestamps ONLY — **zero GPS coordinates (`lat`/`lng`)** and **zero student names**.

### 7.1 Document ID & Exact 18 Keys (`L0` / `L1`)
- **Document ID:** `{busKey}_{tripId}` (must equal `busKey + '_' + tripId`).
- **Exact 18 keys (`L0`):**
  - `schemaVersion` (`1`), `orgId` (`== {orgId}`), `busKey` (`1..64`), `tripId` (`12` chars), `driverUid` (`== request.auth.uid`), `shift` (`MORNING | EVENING`), `date` (ISO `yyyy-MM-dd`), `startedAtMs` (`[2020-01-01, request.time + 10m]`), `endedAtMs` (`>= startedAtMs`, `<= request.time + 10m`), `endedBy` (`DRIVER | AUTO_MAX_TIME | RECOVERY`), `distanceKm` (`number` in `0..500`), `pingsSent` (`int` in `0..5000`), `stopsReached` (`List<Map>` of `<= 40` entries; each entry verified by `L1`: required `order` (`int >= 0`) & `arrivedAtMs` (`int >= 0`), optional `departedAtMs` (`>= arrivedAtMs`) — **zero `lat`/`lng` keys allowed!**), `boardedCount` (`0..120`), `droppedCount` (`0..120`), `absentCount` (`0..120`), `expireAtMs` (epoch ms strictly in `(endedAtMs, endedAtMs + 10 days]`, driver sets `endedAtMs + 8 days`), `serverTime` (`== request.time`).

### 7.2 Immutability, Idempotent Retry & Access
- **Create:** Linked active driver on `ACTIVE` bus (`L2`), exact 18 keys (`L0`), zero coordinate fields anywhere.
- **Update:** **Idempotent re-send only** — same driver (`prev.driverUid == request.auth.uid`), bus still active (`L2`), ONLY `serverTime` (`== request.time`) may differ from the existing document; every other field (counts, timestamps, `stopsReached`, `distanceKm`, `expireAtMs`, `endedBy`, etc.) is strictly immutable.
- **Read:** Linked active driver (`L2`) or authorized school staff (`L3`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school). **Parents / guardians are strictly DENIED.**
- **Delete:** Denied to all clients while the organisation exists; permitted only during full Owner organisation teardown (`u(O)`).

---

## 8. Firestore TTL Policy Setup (M13 `expireAt` Timestamp + Owner One-Time Console / CLI Action)

Both `childBusStatus` and `busTrips` accept an optional **write-once** Firestore `Timestamp` field `expireAt` (added in **M13** alongside existing `expireAtMs` epoch ms):
- **Optional on create:** Documents without `expireAt` remain valid (backward-compatible with T3 builds).
- **Strict equality when present:** `expireAt is timestamp && expireAt.toMillis() == expireAtMs` (still bounded by `expireAtMs <= updatedAtMs/endedAtMs + 10 days`).
- **Write-once / immutable on update:** Neither `childBusStatus` updates (7 mutable keys only) nor `busTrips` updates (`serverTime` only) can add, modify, or delete `expireAt`.
- **Fixtures:** See `tests/fixtures/driver-link/childBusStatus_created_with_expireAt.json` and `tests/fixtures/driver-link/busTrip_valid_with_expireAt.json`.

> **Manual Firebase Console Step (Owner):** Firestore managed TTL deletes expired documents asynchronously (typically within **up to 24 hours** after `expireAt`). Enable TTL once per Firebase project:

### Option A — Firebase Console
1. Open **Firebase Console → Firestore Database → Time-to-live (TTL) → Create policy**.
2. Policy 1: **Collection group** = `childBusStatus`, **TTL field** = `expireAt`.
3. Policy 2: **Collection group** = `busTrips`, **TTL field** = `expireAt`.

### Option B — `gcloud` CLI
```bash
gcloud firestore fields ttls update expireAt \
  --collection-group=childBusStatus \
  --enable-ttl \
  --project=<YOUR_FIREBASE_PROJECT_ID>

gcloud firestore fields ttls update expireAt \
  --collection-group=busTrips \
  --enable-ttl \
  --project=<YOUR_FIREBASE_PROJECT_ID>
```

---

## 9. Strict Membership Gate & Collection-Group Query Note (M13)

Starting in **M13**, every Transport-app backend operation requires the signed-in caller to have an active organisation membership document at `organisations/{orgId}/members/{uid}` with:
- `status == "active"`, AND
- `role in ["DRIVER", "HELPER"]`.

This applies to `busSummaries` (`get`, `list`, `collectionGroup`), `driverLinkCodes` (atomic redeem batch), `busLive` (`get`, `create`, `update`), `childBusStatus` (`get`, `list`, `create`, `update`), and `busTrips` (`get`, `list`, `create`, `update`).
- **Self-unlink exception:** Removing oneself from `busSummaries/{busKey}.driverUids` (`G1('driverUids')`) remains allowed for any signed-in UID in `driverUids` even if their membership was removed or deleted.
- **`collectionGroup("busSummaries")` query requirement:** Because Firestore evaluates security rules statically across collection groups, `collectionGroup("busSummaries")` MUST include `.whereEqualTo("orgId", orgId)` alongside `.whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")`. Direct org-scoped queries `db.collection("organisations/$orgId/busSummaries").whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")` work with or without `.whereEqualTo("orgId", orgId)`.



