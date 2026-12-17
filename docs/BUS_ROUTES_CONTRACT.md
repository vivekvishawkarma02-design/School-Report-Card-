# Public Bus Route Contract v1 (`organisations/{orgId}/busRoutes/{busKey}`)

> **Status:** Active (Main App Staff-Side Publisher — TASK M17)
> **Scope:** Public, zero-PII bus route stops, scheduled times, and optional map coordinates published by the Main App (`com.vivek.schoolreportcard`) for guardian consumption in the Parent App (`com.vivek.schoolparent`).
> **Cloud Functions:** None (written directly by authorized school staff via `BusRoutePublisher`).

---

## 1. Document Path & Lifecycle

- **Path:** `organisations/{orgId}/busRoutes/{busKey}`
  - `busKey` = stable Firestore transport route document ID (`1..64` chars, `^[a-zA-Z0-9_\-]+$`), matching `busSummaries/{busKey}`, `busViewers/{busKey}`, and `childSummaries/{childKey}.transport.busKey`.
- **Active bus with `>= 1` stops:** Publishes both `MORNING` (declared forward stop order `1..N`, using `stop.pickupTime` as `timeLabel`) and `EVENING` (reverse stop order `1..N`, `timeLabel = ""`).
- **Active bus with `0` stops:** Skipped (`BusRouteEngine.buildRoute` returns `null`; no empty placeholder doc written).
- **Inactive / archived / deleted bus:** Publishes `shifts: []` (`BusRouteEngine.buildEmptyRoute` on delete, or `buildRoute` when `!route.active`) so guardians never see stale stops.
- **Deletion:** Denied outside organisation teardown (`allow delete: if u(O);` — Owner deleting `organisations/{orgId}` in the same teardown batch). Included in `OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS` (**97** org subcollections).

---

## 2. Exact Document Schema (`schemaVersion = 1`)

### Top-Level Fields (Strict Allow-List)

| Field | Type | Required | Constraints / Notes |
|---|---|---|---|
| `schemaVersion` | `Int` | Yes | Must be `1` |
| `orgId` | `String` | Yes | Matches path `{orgId}` |
| `busKey` | `String` | Yes | Matches path `{busKey}` (`1..64` chars) |
| `vehicleClass` | `String` | Yes | `"BUS"` or `"VAN"` (derived via `TransportPlanEngine.classifyVehicleClass`) |
| `shifts` | `List<Map>` | Yes | `0..2` entries (`MORNING`, `EVENING`). Empty `[]` when bus is inactive/deleted. |
| `updatedAtMs` | `Long` | Yes | Epoch ms (`>= 2020-01-01`, `<= request.time + 5 min`) |
| `truncated` | `Boolean` | No | Optional; set to `true` only when source stops exceeded `40` |

### `shifts[]` Element (2 keys)

| Field | Type | Required | Constraints |
|---|---|---|---|
| `shift` | `String` | Yes | `"MORNING"` or `"EVENING"` |
| `stops` | `List<Map>` | Yes | `0..40` stops |

### `shifts[].stops[]` Element (Strict Allow-List: 3 required + 3 optional keys)

| Field | Type | Required | Constraints |
|---|---|---|---|
| `order` | `Int` | Yes | `0..99` (1-based stop sequence in this shift) |
| `name` | `String` | Yes | `1..60` chars (sanitized via `ChildSummarySanitizer`) |
| `timeLabel` | `String` | Yes | `""` or `"HH:mm"` (`^$\|^([01][0-9]\|2[0-3]):[0-5][0-9]$`) |
| `stopId` | `String` | No | Optional stable stop ID (`<= 64` chars), matching `childSummaries.transport.stopId` |
| `lat` | `Number` | No | Optional latitude (`-90..90`). **Must be present if and only if `lng` is present.** |
| `lng` | `Number` | No | Optional longitude (`-180..180`). **Must be present if and only if `lat` is present.** |

### Sample Valid Document (`tests/fixtures/driver-link/busRoute_valid.json`)

```json
{
  "schemaVersion": 1,
  "orgId": "org_1",
  "busKey": "bus_north_1",
  "vehicleClass": "BUS",
  "shifts": [
    {
      "shift": "MORNING",
      "stops": [
        { "order": 1, "stopId": "st_1", "name": "Main Gate", "timeLabel": "07:10", "lat": 26.8467, "lng": 80.9462 },
        { "order": 2, "stopId": "st_2", "name": "Station Chowk", "timeLabel": "07:25" }
      ]
    },
    {
      "shift": "EVENING",
      "stops": [
        { "order": 1, "stopId": "st_2", "name": "Station Chowk", "timeLabel": "" },
        { "order": 2, "stopId": "st_1", "name": "Main Gate", "timeLabel": "", "lat": 26.8467, "lng": 80.9462 }
      ]
    }
  ],
  "updatedAtMs": 1796800000000
}
```

---

## 3. Zero-PII Guarantee

`BusRouteEngine`, `BusRouteLocalSchemaValidator`, and `firestore.rules` (`match /busRoutes/{I}` helpers `N0`, `N1`, `N2`) strictly forbid any personal or commercial data in `busRoutes`:
- Never includes driver name, driver phone, conductor name/phone, licence number, contractor contact, monthly fee/rent, student names/keys, or guardian UIDs.
- Partial coordinates (`lat` without `lng` or vice versa) and out-of-range coordinates are dropped on build and rejected by security rules.
- Main App stop coordinates are entered permission-free via `StopLocationParser` & `TransportRouteEditorDialog` (`Add/Edit/Clear Location`, `Open in Maps`, `q=loc:`, offline short-link guidance; zero location permissions). See `docs/BUS_CONTRACT_V1_1.md`.

---

## 4. Access Control & `busViewers` Coverage

| Caller | `get` | `list` | `create` / `update` | `delete` |
|---|---|---|---|---|
| **Guardian in `busViewers/{busKey}.guardianUids`** | **ALLOW** (point `get` only) | DENY | DENY | DENY |
| **Other guardian / unlinked parent** | DENY | DENY | DENY | DENY |
| **Owner / active staff (`transport`/`settings` edit, school-scoped)** | **ALLOW** | **ALLOW** | **ALLOW** (valid schema) | Teardown only (`u(O)`) |
| **Active staff (`transport`/`settings` view, or `students`/`studentRegister` edit, school-scoped)** | **ALLOW** | **ALLOW** | DENY | DENY |
| **Driver / Helper / Teacher / Fee Clerk / Librarian / Outsider / Anon** | DENY | DENY | DENY | DENY |

- **FREE-plan bus coverage (M17 audit):** `busViewers/{busKey}` lists guardians for **every active bus** with assigned active students — including FREE-plan vehicles without live GPS — so parents of FREE-plan buses can always read `busRoutes/{busKey}` to view stop order and pickup timings.
- **Read lookup budget:** Guardian `get` uses at most **2** document checks (`members/{uid}` + `busViewers/{busKey}`); staff `get`/`write` uses at most **2** document checks (`members/{uid}` + `busSummaries/{busKey}`).

---

## 5. Golden & Negative Contract Fixtures

- `tests/fixtures/driver-link/busRoute_valid.json` — valid 2-shift route with mixed coords / no-coords stops
- `tests/fixtures/driver-link/busRoute_invalid_coords.json` — rejected (`lat` without `lng`)
- `tests/fixtures/driver-link/busRoute_pii.json` — rejected (`driverName` / `driverPhone` PII keys)
- `tests/fixtures/driver-link/busRoute_41_stops.json` — rejected (`41 > 40` stops)
