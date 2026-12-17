# Bus Summary Publish Triggers (`TASK M10` Audit & Cost Estimate)

Every Main App school-side mutation that publishes or updates `organisations/{orgId}/busSummaries/{busKey}` flows through `BusSummaryPublisher` and is audited below.

---

## 1. Publishing Safeguards & Pipeline

- **Single pipeline**: `BusSummaryPublisher.enqueue(...)` (debounced) and `BusSummaryPublisher.publishImmediate(...)` (link-code bootstrap & manual sync).
- **1,500 ms debounce & batch chunking**: Rapid edits for the same `busKey` coalesce for `1,500 ms` (`DEBOUNCE_MS = 1_500L`) and flush inside Firestore `WriteBatch` chunks (`MAX_BATCH_SIZE = 400`) via `SetOptions.mergeFields(...)`, preserving server-side `driverUids` and `lastLinkCode` and calling `FieldValue.delete()` if `vehicleChecks` becomes empty.
- **Deterministic SHA-256 deduplication**: `BusSummaryEngine.computeStableContentHash` hashes route, stop, student, status, bus metadata, and `vehicleChecks` expiry dates while excluding `updatedAtMs`, `publishedAtMs`, `driverUids`, `lastLinkCode`, and `summaryHash`. Identical rebuilds skip the Firestore write (`UNCHANGED`).
- **Diagnostics ring buffer**: `BusSummaryPublisher.diagnostics` keeps the last **10 triggers** per `busKey` alongside last publish timestamp, UTF-8 byte count, `truncated` flag, and last error — displayed inside the Transport **"ड्राइवर-लिंक जाँच / Driver link check"** health card and the Owner/Settings Link Self-Test screen.
- **Zero-read cold avoidance**: Only runs in-memory over already loaded school/route/student/vehicle state after `.onSuccess` of a persisted school write (`stateOverride` prevents listener races).

---

## 2. Trigger Audit Table (`BusSummaryTrigger` — All 8 Categories)

| `BusSummaryTrigger` | Entry Point(s) | File(s) | Scope Published |
|---|---|---|---|
| `ROUTE_OR_STOP_EDIT` | `saveTransportRouteRecord`, `deleteTransportRouteRecord` | `ui/ExamsStockTransportViewModelExtensions.kt`, `ui/DriverBridgeViewModelExtensions.kt` | Target `busKey` (marked `INACTIVE` & students cleared on route delete) |
| `BUS_OR_DRIVER_EDIT` | `toggleTransportRouteActive` (active/inactive bus, shift/name/number update) | `ui/ExamsStockTransportViewModelExtensions.kt` | Target `busKey` (`status` = `ACTIVE` \| `INACTIVE`) |
| `STUDENT_TRANSPORT_CHANGE` | `assignStudentToTransportRoute`, `removeStudentFromTransportRoute`, `moveAllStudentsFromRoute`, `bulkAssignOrMoveTransportStudents`, `bulkChangeStudentTripType`, `bulkSetStudentTransportMonths`, `bulkRemoveStudentsFromTransport`, `applyLegacyTransportMigration` (via `ParentBridgeViewModelExtensions` hook) | `ui/ExamsStockTransportViewModelExtensions.kt`, `ui/ParentBridgeViewModelExtensions.kt` | Active buses in affected school (hash-deduped so only changed buses write) |
| `STUDENT_PROFILE_EDIT` | `saveStudent` (name/class/section/roll/photo), `saveStudentConsentRecord` (photo consent), `confirmStudentsCsvImport`, `executeSessionPromotion`, `undoSessionPromotion` | `ui/SchoolViewModelStudentsAndMarks.kt`, `ui/PrivacyDpdpViewModelExtensions.kt`, `ui/ParentBridgeViewModelExtensions.kt`, `ui/SessionPromotionImportBackupViewModelExtensions.kt` | Buses in school carrying the edited/imported/promoted transport students (hash-deduped) |
| `STUDENT_LEFT_OR_ARCHIVE` | `executeAtomicStudentLeave` (TC / Drop / Leaving), `cancelTcAndRestoreStudent`, `readmitLeftStudent`, `archiveStudent`, `restoreStudent` | `ui/SchoolViewModel.kt`, `ui/StudentLeavingViewModelExtensions.kt`, `ui/ParentBridgeViewModelExtensions.kt`, `ui/SafeRenameAndDeleteViewModelExtensions.kt` | Buses in school (immediately removes `LEFT`/`ARCHIVED`/TC student or restores them) |
| `VEHICLE_DOC_EDIT` | `saveTransportVehicleDocument`, `deleteTransportVehicleDocument` (via `ExamsStockTransportViewModelExtensions` / `DriverBridgeViewModelExtensions`) | `ui/ExamsStockTransportViewModelExtensions.kt`, `ui/DriverBridgeViewModelExtensions.kt` | Buses in school (updates `vehicleChecks` expiry dates; skips writes if expiry dates unchanged) |
| `DRIVER_LINK_OR_REVOKE` | `generateDriverLinkCodeForBus` (bootstraps missing `busSummaries/{busKey}`), `removeLinkedDriverFromBus`, `revokeDriverLinkCodeForBus` | `data/cloud/DriverLinkRepository.kt`, `ui/DriverBridgeViewModelExtensions.kt` | Single `busKey` |
| `MANUAL_SYNC` | `syncBusSummaryNow` (from `BusDriverLinkDialog` **"सिंक करें / Sync bus data"** or `ParentLinkSelfTestScreen`) | `ui/DriverBridgeViewModelExtensions.kt`, `ui/DriverLinkComponents.kt`, `ui/ParentLinkSelfTestScreen.kt` | Single selected `busKey` (`forceWrite = true`) |

---

## 3. Estimated Extra Firestore Writes / Day (1,000-Student / 15-Bus School)

> **Note:** The numbers below are an operational **estimate** (not a metered benchmark) for a typical 1,000-student, 15-bus Indian school (~35–55% students using school transport, ~25–40 students/bus), assuming steady mid-session operation with `1,500 ms` debounce and SHA-256 hash deduplication active.

| Trigger Group | Estimated Daily Activity (1,000 students / 15 buses) | Buses Whose Hash Changes | Estimated Extra Writes / Day |
|---|---|---:|---:|
| **Route / stop / bus status edits** (`ROUTE_OR_STOP_EDIT`, `BUS_OR_DRIVER_EDIT`) | ~1–3 route or stop adjustments/day | 1 bus each | **~1–3** |
| **Student transport assign / move / remove** (`STUDENT_TRANSPORT_CHANGE`) | ~2–5 student transport updates/day (bulk moves coalesced) | 1–2 buses each | **~3–8** |
| **Student profile / photo consent / leaving / archive** (`STUDENT_PROFILE_EDIT`, `STUDENT_LEFT_OR_ARCHIVE`) | ~5–15 student edits/day across school; ~35% use transport & fewer change summary fields (`childName`, `className`, `section`, `rollNo`, `photoUrl`, `status`) | 0–1 bus per transport student | **~2–6** |
| **Vehicle expiry date updates** (`VEHICLE_DOC_EDIT`) | Occasional (~0–1/day; yearly/half-yearly renewals) | 1 bus when expiry changes | **~0–1** |
| **Driver link / manual sync** (`DRIVER_LINK_OR_REVOKE`, `MANUAL_SYNC`) | Occasional (~0–2/day after initial setup) | 1 bus each | **~0–2** |
| **Estimated Steady-State Total** | — | — | **~6–20 writes/day** *(peak start-of-session setup/promotion days: ~15–60 batched writes across 15 bus docs)* |

- **Main App read overhead**: **0 extra Home-launch reads** (`DriverLinkRepository` fetches `busSummaries/{busKey}` and `driverLinkCodes` only on demand when staff open the `"ड्राइवर लिंक / Driver link"` dialog on a bus card).
- **Future Transport Driver App read footprint**: 1 collection-group query (`busSummaries` where `driverUids array-contains uid`) per linked driver, typically returning **1–2 small bus docs** instead of scanning students/routes/vehicles.

---

## 4. M11 Additive Triggers & Write-Cost Estimate (`busViewers` + `busLive`)

### 4.1 `BusViewerPublisher` Pipeline (`busViewers/{busKey}`)
- **1,500 ms debounce + SHA-256 hash dedup**: Normal edits (`ROUTE_OR_STOP_EDIT`, `BUS_OR_DRIVER_EDIT`, `STUDENT_TRANSPORT_CHANGE`, `STUDENT_PROFILE_EDIT`, `PARENT_GUARDIAN_LINKED`, `MANUAL_SYNC`) coalesce for `1,500 ms` and skip unchanged viewer sets via SHA-256 hash (`UNCHANGED`).
- **Immediate non-debounced revocation (`publishImmediate`)**: Security-sensitive events — `STUDENT_LEFT` (TC/drop/leave), `STUDENT_ARCHIVED`, `STUDENT_ERASED`, `GUARDIAN_UNLINKED`, and `ROUTE_DELETED` — flush immediately so departed/unlinked guardians lose `busLive` read access right away.
- **On-demand guardian UID cache warm-up**: When `DriverBridgeViewModelExtensions` resolves `childKey -> guardianUids`, it uses point/documentId `whereIn(FieldPath.documentId(), chunk10)` queries strictly for assigned transport students whose `guardianUids` aren't cached yet (**0 Home-launch reads**).

### 4.2 Estimated Extra Daily Firestore Writes (1,000-Student / 15-Bus School)
- **`busViewers` maintenance (Main App)**:
  - Student transport changes / new parent link / leave or archive: **~2–10 writes/day** across affected `busViewers/{busKey}` docs (`400`-op batched; unchanged hashes skipped).
  - Route / stop coordinate edits: **`0` `busViewers` writes** (viewer UIDs unchanged -> hash dedup skips write; only `busSummaries/{busKey}` writes once).
- **`busLive` telemetry (Transport Driver App during active trips)**:
  - Steady ping interval (10–20s moving / 60s stopped) for ~2 x 45 min shifts/day across 15 buses: **~150–300 overwrites/bus/day (~2,250–4,500 overwrites/day total)** in place on a single doc per bus (no history collection written).
  - Main App staff **"Check Live Bus"**: **1 single `get()` on tap** (0 listeners); **"End stuck trip"**: **1 `delete` + 1 `auditLog` write** on rare manual reset.

---

## 5. M12 + D7a Additive Triggers & Write-Cost Estimate (`childKeys`, `childBusStatus` & `busTrips`)

### 5.1 Immediate `busSummaries.childKeys` Revocation
- `BusSummaryEngine` includes sorted unique `ACTIVE` student doc IDs in `busSummaries/{busKey}.childKeys` (cap raised from `60` to **`120`** in TASK D7a, plus optional `childKeysTruncated = true` when `> 120`, cleared via `FieldValue.delete()` when `<= 120`).
- `childKeys` is part of `summaryHash`, so adding/moving/removing a student always triggers a publish.
- Security-sensitive removals (`archiveStudent`, `executeAtomicStudentLeave` / TC, and `executeStudentErasure`) call `publishBusSummaryImmediateForStudentChange(...)` (non-debounced `publishImmediate`) alongside `publishBusViewersImmediateForStudentChange(...)` so `childKeys` is revoked immediately with zero debounce delay.

### 5.2 Estimated Extra Daily Firestore Writes (1,000-Student / 15-Bus School, ~400 Bus Riders)
- **Main App (`busSummaries.childKeys`)**: **0 extra writes** above M10 baseline (`childKeys` rides inside the existing `busSummaries/{busKey}` document).
- **Driver App (`childBusStatus/{childKey}_{yyyyMMdd}_{M|E}` / legacy `{childKey}_{yyyyMMdd}`)**:
  - ~400 active riders × 2 shifts × marks/day: **~700–1,400 writes/day** across the entire school depending on one-way vs two-way riders.
  - Auto-expired by Firestore TTL after **~8 days** (zero client cleanup writes).
- **Driver App (`busTrips/{busKey}_{tripId}`)**:
  - 15 buses × 2 shifts/day (morning + evening) = **~30 writes/day** (single create on trip end, plus rare idempotent retry; counts up to `120`).
  - Auto-expired by Firestore TTL after **~8 days**.
- **Parent App reads (`childBusStatus`)**:
  - Point `get()` per shift doc (`{childKey}_{yyyyMMdd}_M` / `_E`, fallback `{childKey}_{yyyyMMdd}`), returning either the doc or `exists == false` ("Waiting") without permission errors.

---

## 6. M17 Additive Triggers (`busRoutes`) & `busViewers` FREE-Plan Audit

### 6.1 `BusRoutePublisher` Pipeline (`organisations/{orgId}/busRoutes/{busKey}`)
- **Triggers (`BusRouteTrigger`):**
  - `ROUTE_SAVED`: fired alongside `scheduleBusSummarySyncForBus` / `scheduleBusSummarySyncForSchool` whenever a route or its stops/timings/coordinates are saved (`saveTransportRouteRecord`, `ROUTE_OR_STOP_EDIT`, `BUS_OR_DRIVER_EDIT`).
  - `ROUTE_TOGGLED`: fired on active/inactive route toggle or plan changes (`toggleTransportRouteActive`, `TRANSPORT_PLAN_CHANGE`). Inactive buses publish `shifts: []`.
  - `ROUTE_DELETED`: fired immediately (`publishImmediate`, `forceWrite = true`) from `onTransportRouteDeletedForBusSummary` with `shifts: []` so parents never see stale stops after deletion.
  - `MANUAL_SYNC`: fired from `syncBusSummaryNow`.
- **Zero-stop skip & dedup:** Active buses with 0 stops are skipped (`buildRoute` returns `null`). All non-immediate writes debounce for `1,500 ms`, validate locally via `BusRouteLocalSchemaValidator`, and skip unchanged payloads via SHA-256 `routeHash`.
- **Estimated extra writes/day (15-bus school):** **~0–3 writes/day** steady state (only when route stops, pickup times, coordinates, or active status change).

### 6.2 `busViewers` FREE-Plan Audit Fix
- Verified that `BusViewerEngine.buildViewers(...)` is plan-agnostic (lists guardians of all assigned `ACTIVE` students for both FREE-plan no-GPS buses and PAID GPS buses).
- Fixed a trigger gap in `DriverBridgeViewModelExtensions.scheduleBusSummarySyncForSchool`: `BusSummaryTrigger.TRANSPORT_PLAN_CHANGE` now also maps to `BusViewerTrigger.ROUTE_OR_BUS_EDIT` so newly added or toggled FREE-plan buses always publish `busViewers/{busKey}` for `busRoutes/{busKey}` guardian reads.



