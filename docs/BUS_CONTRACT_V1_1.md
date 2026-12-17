# School Bus Backend Contract v1.1 (TASK D7a — Backward-Compatible Transition)

> **Status:** Active Backend & Main App Release (`TASK D7a`)  
> **Scope:** `firestore.rules`, Main App (`com.vivek.schoolreportcard`) publishers & UI, and backward-compatible schema/rules transition for the Transport App (`T9` follow-up) and Parent App (`P-bus` follow-up).  
> **Zero-Permission / Zero-PII Guarantee:** Adds **zero** Android permissions (`AndroidManifest.xml` has zero location permissions), **zero** new Cloud Functions, **zero** new fields containing driver/student PII in public/live docs, and preserves strict `DRIVER`/`HELPER` membership isolation.

---

## 1. Transition Window & Compatibility Rules

No production pilot data exists yet, while existing Transport (v1) and Parent (v1) client builds read/write the v1 doc shape. During the **v1 -> v1.1 transition window**, `firestore.rules` and Main App domain helpers accept **both** formats simultaneously until `T9` and `P-bus` ship and legacy builds are retired:

| Area | Legacy v1 (Kept Valid) | New v1.1 (Enabled Now) | Client Adoption Task |
|---|---|---|---|
| `childBusStatus` Doc ID | `{childKey}_{yyyyMMdd}` | `{childKey}_{yyyyMMdd}_M` (`MORNING`) & `{childKey}_{yyyyMMdd}_E` (`EVENING`) | Transport (`T9`), Parent (`P-bus`) |
| `childBusStatus` Update Crew | Same creator `driverUid` on `ACTIVE` bus | **Either** linked active `DRIVER` or `HELPER` on the same `ACTIVE` bus (`driverUid` stays immutable initial marker) | Transport (`T9`) |
| `busSummaries.childKeys` Cap | `<= 60` (`childKeysTruncated` when `> 60`) | **`<= 120`** (`childKeysTruncated` when `> 120`) | Transport (`T9` read-compatible now) |
| `busTrips` Student Counts | `0..60` | **`0..120`** (`boardedCount`, `droppedCount`, `absentCount`) | Transport (`T9`) |
| `busLive` Status & Note Codes | `10`-key `ENDED`, optional `RUNNING` telemetry | Optional `statusCode` (`RUNNING \| DELAYED \| BREAKDOWN \| ARRIVED \| ENDED`) + `statusNoteCode` (`TRAFFIC \| TYRE \| ENGINE \| OTHER`); `ENDED` clears `statusNoteCode` + telemetry (`10` keys or `11` keys with `statusCode == 'ENDED'`) | Transport (`T9`), Parent (`P-bus`), Main App (`DriverLinkHealthCard`) |
| Stop Location Coordinates | Free-text/coords paste without dedicated hints | Explicit `Add/Edit/Done Location`, `Clear Location`, `Open in Maps` (`>= 48.dp`), `q=loc:` parsing & offline short-link guidance (`maps.app.goo.gl`, `goo.gl/maps`, `g.co/maps`) | Main App (`TransportRouteEditorDialog` — shipped in D7a) |

---

## 2. Shift-Aware `childBusStatus` Doc IDs & Co-Marking (`PC-2`, `DC-1`, `DC-5`)

### 2.1 Accepted Document IDs (`ChildBusStatusContract` + `K0`)
Path: `organisations/{orgId}/childBusStatus/{docId}`

Given `baseId = "{childKey}_{yyyyMMdd}"` (where `yyyyMMdd` strips hyphens from `date` `"yyyy-MM-dd"`):
1. **Legacy v1:** `{childKey}_{yyyyMMdd}` (allowed with `shift` = `"MORNING"` or `"EVENING"`).
2. **Shift-aware v1.1 (Recommended for Morning + Evening riders):**
   - `{childKey}_{yyyyMMdd}_M` — **requires** `shift == "MORNING"` (`_M` with `EVENING` is **DENIED**).
   - `{childKey}_{yyyyMMdd}_E` — **requires** `shift == "EVENING"` (`_E` with `MORNING` is **DENIED**).
3. Any other suffix (e.g., `_MORNING`, `_X`, `_m`) is **DENIED**.

### 2.2 Guardian Single-`get()` Missing-Doc & Existing-Doc Read (`K5`)
- Linked guardians may `get` either `{childKey}_{yyyyMMdd}_{M|E}` or legacy `{childKey}_{yyyyMMdd}`. `list` remains strictly **DENIED**.
- **Missing doc (`resource == null`):**
  - If `docId` matches `^.+_[0-9]{8}$`, rules slice `childKey = docId[0 : docId.size() - 9]` and verify `K5(O, childKey)` (`1 get()` on `childSummaries/{childKey}`).
  - If `docId` matches `^.+_[0-9]{8}_[ME]$`, rules slice `childKey = docId[0 : docId.size() - 11]` and verify `K5(O, childKey)`.
- Thus Parent `P-bus` can probe `{childKey}_{yyyyMMdd}_M` and `{childKey}_{yyyyMMdd}_E` (with legacy `{childKey}_{yyyyMMdd}` fallback) and treat missing docs (`exists == false`) cleanly as **"Waiting for bus / बस की प्रतीक्षा"** with zero permission errors.

### 2.3 Crew Co-Marking (`DRIVER` + `HELPER`) & Immutable `driverUid`
- **Create:** Requires `B(I) && K0(A(), O, I) && G(A().driverUid) && K3(O, A().busKey, A().childKey)`. Caller must be an active `DRIVER` or `HELPER` member in `organisations/{O}/members/{uid}` (`O2(O, busKey)` -> `O1(O) && p() in bs.driverUids && bs.status == 'ACTIVE'`), `driverUid` MUST equal `request.auth.uid`, `childKey` must be in `busSummaries/{busKey}.childKeys`, initial `status in ['BOARDED', 'ABSENT', 'NOT_BOARDED']`, and `date` within IST `±1` day.
- **Update:** Requires `B(I) && K0(A(), O, I)`, strictly the **7 mutable keys** (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`), **`O2(O, E().busKey)`** (any active linked `DRIVER` or `HELPER` on the **same `ACTIVE` bus**), and `K4(E().status, A().status)`.
  - **`driverUid` stays immutable** via the 7-key diff allow-list (`c8`), preserving who originally created ("marked by") the boarding record while allowing the bus's linked `HELPER` or co-driver to update `BOARDED -> DROPPED` or undo `DROPPED -> BOARDED`.
  - Unlinked drivers/helpers or crew assigned to a different bus remain **DENIED**.
  - `shift`, `tripId`, `childKey`, `busKey`, `date`, `expireAtMs`, `expireAt`, `orgId`, and `schemaVersion` remain strictly immutable.

---

## 3. Raised Student Roster & Trip Count Caps (`120`, `DC-2`)

- **`busSummaries/{busKey}.childKeys` (`I0`, `BusSummaryContract.MAX_CHILD_KEYS_PER_BUS = 120`):**
  - Raised from `60` to **`120`** unique sorted `ACTIVE` assigned student doc IDs (`1..64` chars each).
  - `childKeysTruncated = true` is set only when active assigned student count exceeds `120` (and omitted / deleted when `<= 120`).
  - `stops[].students` remains capped at **`60`** (`M2`) inside the `< 90,000`-byte document budget (`~2 KB` for `120` child keys fits comfortably).
- **`busTrips/{busKey}_{tripId}` (`L0`):**
  - `boardedCount`, `droppedCount`, and `absentCount` integer ranges raised from `0..60` to **`0..120`**.
- **Main App UI Warnings (`> 120`):**
  - `TransportRoutesTab` and `DriverLinkHealthCard` warn staff when active assigned students on a bus exceed `120` (`> 120`), explaining that only the first `120` students can be linked for driver boarding (`driver_link_health_over_120_warning`).

---

## 4. `busLive` Status & Note Codes (`statusCode` & `statusNoteCode`, `DC-3`)

Two additive optional enum fields on `organisations/{orgId}/busLive/{busKey}` (`BusLiveStatusCode`, `BusLiveStatusNoteCode`, rules `J4` / `J6`) allow the Driver App to broadcast structured zero-PII bus status updates for Parents and School Staff:

| Field | Type | Allowed Values | Invariants (`J4` + `J6`) |
|---|---|---|---|
| `statusCode` | `String?` *(optional)* | `"RUNNING"`, `"DELAYED"`, `"BREAKDOWN"`, `"ARRIVED"`, `"ENDED"` | When `status == "RUNNING"`, `statusCode` (if present) **must** be in `["RUNNING", "DELAYED", "BREAKDOWN", "ARRIVED"]`. When `status == "ENDED"`, `statusCode` (if present) **must** be `"ENDED"`. |
| `statusNoteCode` | `String?` *(optional)* | `"TRAFFIC"`, `"TYRE"`, `"ENGINE"`, `"OTHER"` | Allowed **only when `status == "RUNNING"`**. **Forbidden on `ENDED`** (must be omitted / stripped when ending the trip). |

- **`ENDED` Write Contract (`J6`):**
  - Legacy v1 (`10` keys: `schemaVersion`, `orgId`, `busKey`, `driverUid`, `tripId`, `shift`, `status = "ENDED"`, `startedAtMs`, `updatedAtMs`, `serverTime`) remains valid.
  - v1.1 (`11` keys: the same `10` keys + `statusCode = "ENDED"`) is also accepted.
  - Any `ENDED` write carrying `lat`, `lng`, `accuracyM`, telemetry fields, or `statusNoteCode` (e.g., 12 keys) is **DENIED**.
- **UI Rendering:** `DriverLinkHealthCard` maps `statusCode` & `statusNoteCode` via `p10Label` to single-language Hindi/English badges (`live_bus_status_code_badge`, `live_bus_status_note_badge`) and shows nothing extra for legacy v1 docs lacking those fields.

---

## 5. Permission-Free Stop Coordinate Entry (`DC-7`)

- **Manifest Guarantee:** `app/src/main/AndroidManifest.xml` continues to declare **zero** `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, or `ACCESS_BACKGROUND_LOCATION` permissions.
- **`StopLocationParser` (`app/src/main/java/com/example/domain/StopLocationParser.kt`):**
  - Parses raw `lat, lng` (comma/semicolon/whitespace separated), Google Maps `@lat,lng`, `?q=lat,lng`, `?q=loc:lat,lng`, `?ll=lat,lng`, `?query=lat,lng`, `!3d<lat>!4d<lng>`, and `geo:lat,lng` URIs (`[-90, 90]`, `[-180, 180]`, rejecting `(0.0, 0.0)` Null Island).
  - Detects shortened map URLs (`maps.app.goo.gl`, `goo.gl/maps`, `g.co/maps`) with `ShortLinkOfflineExplanation` explaining clearly why shortened links cannot be expanded offline and instructing staff to paste the expanded URL or `"lat, lng"` coordinates from Google Maps.
- **Editor UX (`TransportRouteEditorDialog.kt`):**
  - Per-stop compact action row (`>= 48.dp` touch targets via `minimumInteractiveComponentSize()`): `Add Location` / `Edit Location` (`stop_action_location_btn_$idx`), `Clear` (`stop_clear_location_btn_$idx`), and `Open in Maps` (`stop_open_maps_btn_$idx`), keeping coordinate inputs hidden cleanly until `Add/Edit Location` is tapped.
  - Validation feedback via localized `FormField` (`stop_edit_location_error_$idx`).

---

## 6. Rules Scope & Verification Summary

- **`firestore.rules` Scope & Size (Zero DB/Org Function Growth):**
  - `/databases/{database}/documents`: **`88`** (`<= 88` invariant)
  - `/organisations/{O}`: **`99`** (`<= 100` limit)
  - Total functions: **`355`** (`<= 360`)
  - Source: **`130,133 B`** | Full AST: **`650,151 B`** | Stripped AST: **`199,229 B`** (`30,771 B` under `230 KB` CI limit; `15,771 B` under `215 KB` guard; `56,771 B` under Firebase `256 KB` cap).
- **Differential & Emulator Verification:**
  - `tests/rules-decisions.snapshot.json`: **`2,689` total probes** (`2,657` baseline with **1** expected `D7a-1` flip on `ext.m12.busSummaries.childKeys_over60.S1_EDIT` `DENY -> ALLOW` + **`32` new `ext.d7a.*` probes** covering shift IDs, crew co-marking, `120`/`121` caps, and `busLive` `statusCode`/`statusNoteCode`).
  - Verified against Firestore Emulator (`firestore.d7a-bus-contract.test.js`, `firestore.differential.test.js`, `firestore.busboarding.test.js`, `firestore.buslive.test.js`, `firestore.m17-parent-data.test.js`, `firestore.transport-membership.test.js`, `firestore.size-and-equivalence.test.js`, `firestore.driver-link-contract.test.js`, `firestore.transport.test.js`) plus Kotlin unit & Robolectric suites (`D7aBusContractDomainTest`, `D7aBusUiRobolectricTest`, `M12BusBoardingBackendTest`).
