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
