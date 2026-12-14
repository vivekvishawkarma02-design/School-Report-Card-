# Transport Backend Security Rules Reference (M10 + M11 + M12 + M13 + M14 + M17)

Complete access-control reference for all nine Transport / Driver / Parent-Live / Route / Plan Firestore collections under `/organisations/{orgId}/`.

> **Additive Guarantee:** Every M10–M17 rule was added inside its own leaf `match` block with **zero** new functions added to `/databases/{database}/documents` (`88/100`) or `/organisations/{O}` (`88/100`). M17 is strictly additive with **0** flips across all `2,525` pre-M17 differential emulator probes (`+112` `ext.m17.*` = `2,637` total).

---

## 1. Access Matrix Across All 9 Transport Backend Collections

| Collection | Local Helpers | Linked Driver (`me() in busSummaries.driverUids` & `ACTIVE` & active `DRIVER`/`HELPER`) | Linked Parent / Guardian | School Staff (`transport` / `settings` / `students` in bus school) | Owner / Org Teardown | Unauthenticated / Outsider |
|---|---|---|---|---|---|---|
| `busSummaries/{busKey}` | `I0, I1, I2, I4, I5, I8, M0, M2` (+ DB `I3`) | `get`, `list` (when `ACTIVE` & active `DRIVER`/`HELPER`); `update` self-unlink (`G1`) or atomic link redeem (`G0`) | **DENY** | `get`/`list` (`I5`); `create`/`update` (`I4`, preserves `driverUids`, publishes `childKeys <= 60` and optional all-or-none 8-key M14 plan block validated by `M0`); revoke driver (`I7`) | Full write + `delete` (`c4`) | **DENY** |
| `driverLinkCodes/{CODE}` | `I9` *(+ org shared `F8, F9, H9, I6`)* | `get` (signed-in valid code); `update` atomic redeem (`H9` & `I9`) | **DENY** | `list` (`transport`/`settings` edit); `create` (`F8`); `update` revoke (`I6`) | Full + `delete` (`c4`) | **DENY** |
| `busViewers/{busKey}` | `J0, J1, J2` | **DENY** (never sees guardian UIDs) | **DENY** | `get`/`list` (`J1`); `create`/`update`/`delete` (`J2`) | Full + `delete` (`c4`) | **DENY** |
| `busLive/{busKey}` | `J3..J9` | `get` (`J7`); `create`/`update` START/PING/END (`J6`, strips coords on `ENDED`) | `get` ONLY (`J3`: `me() in busViewers.guardianUids` — 1 `get()`); `list` **DENY** | `get`/`list` (`J8`); `delete` ("End stuck trip", `J9`) | Full + `delete` (`c4`) | **DENY** |
| `busRoutes/{busKey}` *(M17)* | `N0..N5` | **DENY** (all ops — driver reads `busSummaries` instead) | `get` ONLY (`N3`: `me() in busViewers.guardianUids` — 1 `get()`, works on FREE & PAID buses); `list` / `write` **DENY** | `get`/`list` (`N4`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `create`/`update` (`N5` + `N0`: Owner / `transport` edit / `settings` edit; zero PII, `stops <= 40`, paired `lat`/`lng`, `"HH:mm"` times) | Full read/write; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
| `childBusStatus/{childKey}_{yyyyMMdd}` | `K0..K6` | `get`/`list` (`K2`, when `ACTIVE` & `me() in driverUids`); `create` (12 req + 4 opt + opt `expireAt` keys, `status in [BOARDED, ABSENT, NOT_BOARDED]`, IST `±1d`, `childKey in busSummaries.childKeys`, `expireAtMs <= +10d`); `update` (7 mutable keys only, `K4` transition matrix, same `driverUid`) | `get` ONLY (`K5`: linked guardian on `childSummaries/{childKey}` — works on **missing doc** so Parent app renders "Waiting" with 1 `get()`); `list` / `write` **DENY** | `get`/`list` (`K6`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `write` **DENY** | `get`/`list`; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
| `busTrips/{busKey}_{tripId}` | `L0..L3` | `get`/`list` (`L2`); `create` (exact 18 keys + opt `expireAt`, `endedBy in [DRIVER, AUTO_MAX_TIME, RECOVERY]`, `stopsReached <= 40` timestamps only / zero coords, `expireAtMs <= +10d`); `update` (idempotent `serverTime`-only re-send by same `driverUid`) | **DENY** (all ops) | `get`/`list` (`L3`: Owner / `transport` view / `settings` view / `students` edit / `studentRegister` edit in bus school); `write` **DENY** | `get`/`list`; standalone `delete` **DENY**; org teardown `delete` **ALLOW** (`u(O)`) | **DENY** |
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
   - **Scope counts:** `I8` lives inside `busSummaries/{I}` (`6` functions) and `I9` lives inside `driverLinkCodes/{I}` (`1` function), keeping `/databases/{database}/documents` at **`88`** (`<= 100`) and `/organisations/{O}` at **`88`** (`<= 100`).
2. **Child Allow-List Enforcement (`childBusStatus`):**
   - Drivers/Helpers can ONLY create `childBusStatus/{childKey}_{yyyyMMdd}` when `childKey` is present in `busSummaries/{busKey}.childKeys` (`<= 60` `ACTIVE` assigned students).
   - Main App republishes `busSummaries/{busKey}` **immediately** (non-debounced) whenever a student leaves (TC/drop), is archived, or is erased, revoking `childKeys` alongside `busViewers`.
3. **Zero Coordinate History & TTL-Ready `expireAt` Timestamp (M13):**
   - `busLive/{busKey}` overwrites one doc per bus in place and strips `lat`/`lng`/`accuracyM` on `ENDED`.
   - `busTrips/{busKey}_{tripId}` enforces an exact 18-key base schema (`L0`) plus optional write-once `expireAt` (`Timestamp`), where `stopsReached` is a list (`<= 40`) of `{ order, arrivedAtMs, departedAtMs? }` maps (`L1`); any `lat`/`lng`/coordinate key is rejected.
   - Both `childBusStatus` (`K0`) and `busTrips` (`L0`) bound `expireAtMs` to `<= +10 days` (`864,000,000 ms`, driver sets `+8 days`) and accept an optional write-once Firestore `Timestamp` `expireAt` where `expireAt is timestamp && expireAt.toMillis() == expireAtMs`.
4. **Cross-Org Isolation & Tamper Resistance:**
   - Every doc enforces `orgId == {orgId}` and path-bound doc IDs (`{childKey}_{yyyyMMdd}` / `{busKey}_{tripId}`).
   - `DRIVER` and `HELPER` members have zero read/write access to all school collections (`students`, `marks`, `attendance`, `fees`, `teachers`, `childSummaries`, `busViewers`, `members/{other}`, `auditLog`, etc.) — verified by 44 isolation probes.
   - `childBusStatus` enforces `K4` (`DROPPED -> ABSENT`, `DROPPED -> NOT_BOARDED`, and `NOT_BOARDED/ABSENT -> DROPPED` are **DENIED**; `DROPPED -> BOARDED` undo is allowed) and prevents a second driver from overwriting another driver's record (`driverUid` immutable == `me()`).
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


