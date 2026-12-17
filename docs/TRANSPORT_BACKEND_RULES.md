# Transport Backend Security Rules Reference (M10–M17 + D7a v1.1)

Complete access-control reference for all nine Transport / Driver / Parent-Live / Route / Plan Firestore collections under `/organisations/{orgId}/`. See `docs/BUS_CONTRACT_V1_1.md` for the v1 -> v1.1 transition protocol.

> **Additive Guarantee:** Every M10–M17 & D7a rule stays inside its own leaf `match` block with **zero** new functions added to `/databases/{database}/documents` (`88/100`) or `/organisations/{O}` (`99/100` post-D1, unchanged in D7a; total `355 <= 360`, stripped AST `199,229 B <= 215,000 B`). Across `2,689` differential probes (`2,657` pre-D7a + `32` `ext.d7a.*`), only `ext.m12.busSummaries.childKeys_over60.S1_EDIT` (`D7a-1`) intentionally flipped `DENY -> ALLOW`.

---

## 1. Access Matrix Across All 9 Transport Backend Collections

| Collection | Local Helpers | Linked Driver (`me() in busSummaries.driverUids` & `ACTIVE` & active `DRIVER`/`HELPER`) | Linked Parent / Guardian | School Staff (`transport` / `settings` / `students` in bus school) | Owner / Org Teardown | Unauthenticated / Outsider |
|---|---|---|---|---|---|---|
| `busSummaries/{busKey}` | `I0, I1, I2, I4, I5, M0, M2` (+ Org `I7`, `O0..O4`, DB `I3`) | `get`, `list` (when `ACTIVE` & active `DRIVER`/`HELPER`); `update` self-unlink (`G1`) or atomic link redeem (`G0`) | **DENY** | `get`/`list` (`I5`); `create`/`update` (`I4`, preserves `driverUids`, publishes `childKeys <= 120` *(D7a)* and optional all-or-none 8-key M14 plan block validated by `M0`); revoke driver (`I7`) | Full write + `delete` (`c4`) | **DENY** |
| `driverLinkCodes/{CODE}` | *(inline w/ `O1`)* *(+ org shared `F8, F9, H9, I6`)* | `get` (signed-in valid code); `update` atomic redeem (`H9` & `O1`) | **DENY** | `list` (`transport`/`settings` edit); `create` (`F8`); `update` revoke (`I6`) | Full + `delete` (`c4`) | **DENY** |
| `busViewers/{busKey}` | `J0, J2` (+ Org `O0`, `O3`) | **DENY** (never sees guardian UIDs) | **DENY** | `get`/`list` (`J1`/`O0`); `create`/`update`/`delete` (`J2`) | Full + `delete` (`c4`) | **DENY** |
| `busLive/{busKey}` | `J4, J5, J6, J9` (+ Org `O0, O2, O3, O4`) | `get` (`O2`); `create`/`update` START/PING/END (`J6`, optional `statusCode`/`statusNoteCode`, strips coords & `statusNoteCode` on `ENDED` -> 10 or 11 keys) | `get` ONLY (`O3`: `me() in busViewers.guardianUids` — 1 `get()`); `list` **DENY** | `get`/`list` (`O4`/`O0`); `delete` ("End stuck trip", `J9`) | Full + `delete` (`c4`) | **DENY** |
| `busRoutes/{busKey}` *(M17)* | `N0, N1, N2, N5` (+ Org `O0, O3, O4`) | **DENY** (all ops — driver reads `busSummaries` instead) | `get` ONLY (`O3`: `me() in busViewers.guardianUids` — 1 `get()`, works on FREE & PAID buses); `list` / `write` **DENY** | `get`/`list` (`O4`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `create`/`update` (`N5` + `N0`: Owner / `transport` edit / `settings` edit; zero PII, `stops <= 40`, paired `lat`/`lng`, `"HH:mm"` times) | Full read/write; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
| `childBusStatus/{docId}` | `K0, K1, K3, K4, K5` (+ Org `O0, O2, O3`) | `get`/`list` (`O2`, when `ACTIVE` & `me() in driverUids`); `create` (`{childKey}_{yyyyMMdd}` or `{childKey}_{yyyyMMdd}_{M\|E}`, `G(A().driverUid)`, `status in [BOARDED, ABSENT, NOT_BOARDED]`, IST `±1d`, `childKey in busSummaries.childKeys`, `expireAtMs <= +10d`); `update` (7 mutable keys only, `K4` transition matrix, `O2` co-marking by any linked `DRIVER`/`HELPER` on same `ACTIVE` bus preserving `driverUid`) | `get` ONLY (`K5`: linked guardian on `childSummaries/{childKey}` — works on **missing doc** for `_{yyyyMMdd}` and `_{yyyyMMdd}_{M\|E}` so Parent app renders "Waiting" with 1 `get()`); `list` / `write` **DENY** | `get`/`list` (`O3`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `write` **DENY** | `get`/`list`; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
| `busTrips/{busKey}_{tripId}` | `L0, L1` (+ Org `O0, O2, O3`) | `get`/`list` (`O2`); `create` (exact 18 keys + opt `expireAt`, `endedBy in [DRIVER, AUTO_MAX_TIME, RECOVERY]`, `stopsReached <= 40` timestamps only / zero coords, counts `0..120` *(D7a)*, `expireAtMs <= +10d`); `update` (idempotent `serverTime`-only re-send by same `driverUid`) | **DENY** (all ops) | `get`/`list` (`O3`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `write` **DENY** | `get`/`list`; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
| `transportPlan/{docId}` *(M14)* | *(inline)* | **DENY** (all ops) | **DENY** (all ops) | `get` ONLY when `docId == 'current'` AND `h3(O, 'transport', 'settings')` (non-`DRIVER`/`HELPER`); `list`/`create`/`update`/`delete` **DENY** | `get` on `'current'`; `create`/`update` **DENY** (Admin SDK / Console only); `list`/`delete` **ALLOW** ONLY on org teardown (`u(O)`) | **DENY** |
| `transportPlanRequests/{docId}` *(M14)* | `M1` | **DENY** (all ops) | **DENY** (all ops) | **DENY** (all ops for non-Owner staff) | `get`/`create`/`update`/`delete` on `'current'` (`Q(O)` + `M1` schema); `list`/`delete` on org teardown (`u(O)`) | **DENY** |

---

## 2. Key Security Invariants (Updated for M13)

1. **Strict Driver/Helper Membership Gate (M13 — `I3` / `I8` / `I9` / `J6` / `J7` / `K2` / `L2`):**
   - Every Transport driver path requires **all** of:
     1. Authenticated user (`request.auth != null`),
     2. `organisations/{orgId}/members/{uid}` **exists**,
     3. `member.status == 'active'`,
     4. `member.role in ['DRIVER', 'HELPER']`,
     5. `uid in busSummaries/{busKey}.driverUids` (for bus-scoped reads/writes), and
     6. `busSummaries/{busKey}.status == 'ACTIVE'` *(exception: idempotent `busLive` `ENDED` update stays allowed when a bus turns `INACTIVE` mid-trip while the caller is still an active `DRIVER`/`HELPER` linked to that bus)*.
   - **Self-unlink preserved:** `G1('driverUids')` on `busSummaries/{busKey}` intentionally stays unguarded by `I8` so a removed/unlinked driver can still remove only their own UID cleanly.
   - **Read budget:** `<= 2` document reads per rules check (`members/{uid}` + `busSummaries/{busKey}`).
   - **Scope counts:** All new D7a/M11–M17 logic lives inline or inside leaf `match` blocks (`busSummaries/{I}`: 7, `busLive/{I}`: 4, `busRoutes/{I}`: 4, `childBusStatus/{I}`: 5, `busTrips/{I}`: 2; D1 factored shared org crew/viewer gates `O0..O4` within `99 <= 100`), keeping `/databases/{database}/documents` at **`88`** (`<= 100`) and `/organisations/{O}` at **`99`** (`<= 100`).
2. **Child Allow-List Enforcement (`childBusStatus`):**
   - Drivers/Helpers can ONLY create `childBusStatus/{childKey}_{yyyyMMdd}` or `{childKey}_{yyyyMMdd}_{M|E}` when `childKey` is present in `busSummaries/{busKey}.childKeys` (`<= 120` `ACTIVE` assigned students in D7a, raised from `60`).
   - Main App republishes `busSummaries/{busKey}` **immediately** (non-debounced) whenever a student leaves (TC/drop), is archived, or is erased, revoking `childKeys` alongside `busViewers`.
3. **Zero Coordinate History & TTL-Ready `expireAt` Timestamp (M13 + D7a):**
   - `busLive/{busKey}` overwrites one doc per bus in place, accepts optional `statusCode` (`RUNNING | DELAYED | BREAKDOWN | ARRIVED | ENDED`) & `statusNoteCode` (`TRAFFIC | TYRE | ENGINE | OTHER`, running-only), and strips `lat`/`lng`/`accuracyM`/`statusNoteCode` on `ENDED` (10-key v1 or 11-key v1.1 with `statusCode == 'ENDED'`).
   - `busTrips/{busKey}_{tripId}` enforces an exact 18-key base schema (`L0`, counts `0..120` in D7a) plus optional write-once `expireAt` (`Timestamp`), where `stopsReached` is a list (`<= 40`) of `{ order, arrivedAtMs, departedAtMs? }` maps (`L1`); any `lat`/`lng`/coordinate key is rejected.
   - Both `childBusStatus` (`K0`) and `busTrips` (`L0`) bound `expireAtMs` to `<= +10 days` (`864,000,000 ms`, driver sets `+8 days`) and accept an optional write-once Firestore `Timestamp` `expireAt` where `expireAt is timestamp && expireAt.toMillis() == expireAtMs`.
4. **Cross-Org Isolation & Tamper Resistance:**
   - Every doc enforces `orgId == {orgId}` and path-bound doc IDs (`{childKey}_{yyyyMMdd}` or `{childKey}_{yyyyMMdd}_{M|E}` with `_M` <-> `MORNING` / `_E` <-> `EVENING`, and `{busKey}_{tripId}`).
   - `DRIVER` and `HELPER` members have zero read/write access to all school collections (`students`, `marks`, `attendance`, `fees`, `teachers`, `childSummaries`, `busViewers`, `members/{other}`, `auditLog`, etc.) — verified by 44 isolation probes.
   - `childBusStatus` enforces `K4` (`DROPPED -> ABSENT`, `DROPPED -> NOT_BOARDED`, and `NOT_BOARDED/ABSENT -> DROPPED` are **DENIED**; `DROPPED -> BOARDED` undo is allowed), requires `driverUid == me()` on create, and allows co-updates by any linked active `DRIVER`/`HELPER` on the same `ACTIVE` bus (`O2`) while keeping `driverUid` immutable (`c8`).
   - `busTrips` prevents editing any count, timestamp, distance, `expireAt`, or stop after creation; only an idempotent `serverTime`-only retry by the original driver succeeds.

5. **Transport Plan Integrity (M14 — `M0`, `M1`, `transportRoutes.planPinned`, `appConfig/adsConfig`):**
   - `transportPlan/current` is strictly Admin-only for writes (`create, update: if false;`; `list, delete: if u(O);`).
   - `transportPlanRequests/current` is Owner-only (`Q(O)`) and schema-validated by `M1` (`requestedBusSlots`/`requestedVanSlots` in `0..10`, `months in [1, 3, 6, 12]`, `status == 'requested'`, `contactPhone` matching `^[0-9+]+$` `1..20` chars, `note <= 200`).
   - `busSummaries/{busKey}` enforces all-or-none consistency via local helper `M0`: `PAID` strictly requires `gpsAllowed == true && adsRequired == false && planValidUntilMs > 0 && planGraceUntilMs >= planValidUntilMs`; `FREE` and `OVER_LIMIT` strictly require `gpsAllowed == false && adsRequired == true && planValidUntilMs == 0 && planGraceUntilMs == 0`.
   - `transportRoutes` (`E9` wildcard) allows optional `planPinned` (`bool`) and `createdAtMs` (`int >= 0`), restricting toggling `planPinned` (create `true` or update changing value) strictly to Owner (`Q(O)`).
   - `appConfig/adsConfig` (`z4`) allows optional `bus_slot_price_rs` and `van_slot_price_rs` integers in `1..9999`.

6. **Parent Public Bus Route (`busRoutes/{busKey}` — M17, `N0..N5`):**
   - Strictly zero PII: only `schemaVersion: 1`, `orgId`, `schoolId`, `busKey`, `stops` (`<= 40` entries with `stopId`, `order`, `name`, optional `pickupTime`/`dropTime` `"HH:mm"`, optional paired `lat`/`lng` within `[-90, 90]` / `[-180, 180]`), `updatedAtMs`, and optional `truncated` (`bool`). No driver name/phone, no vehicle registration number, no student/guardian names or UIDs.
   - Reuses `busViewers/{busKey}.guardianUids` (`N3`, 1 `get()`) so parents on **FREE**, **PAID**, and **OVER_LIMIT** buses can read the stop list; `BusViewerPublisher` runs for all active buses regardless of GPS entitlement (including on `TRANSPORT_PLAN_CHANGE`).
   - Drivers and Helpers have zero access to `busRoutes` (they already receive stop data in `busSummaries`). Standalone `delete` is denied; inactive/deleted routes publish `stops = []` to clear cached stops and org teardown deletes the document via `u(O)`.

---

## 3. Out-of-Scope / Future Work

- **Play Billing / Payment Verification for Transport Slots:** Later task; M14 uses manual Firebase Console activation (`docs/TRANSPORT_PLAN_ACTIVATION.md`).
- **Driver App Plan Enforcement (T7) & Parent App Map UI:** Separate repositories; M14 publishes the 8 plan facts on `busSummaries/{busKey}`.
- **Manual Firebase Console TTL Policy Activation (Owner):** Owner must enable Firestore TTL on field **`expireAt`** for collection groups `childBusStatus` and `busTrips` in Firebase Console or via `gcloud` (see `docs/DRIVER_DATA_CONTRACT_V1.md` Section 8; deletion has up to ~24h lag).


