# Follow-Up Implementation Prompts: Transport (`T9`) & Parent (`P-bus`)

Use the exact engineering briefs below after Main App **TASK D7a** lands on `main` (and after running **GitHub Actions → Deploy Firebase (`rules-only`)** so `firestore.rules` v1.1 is live). Full backend contract details live in `docs/BUS_CONTRACT_V1_1.md`.

---

## 1. TASK T9 — Transport Driver App (`com.vivek.schooltransport`): Adopt Bus Contract v1.1

> Copy-paste this prompt into the Transport App repository task:

```text
TASK T9 — Transport Driver App: Adopt Bus Contract v1.1 (Shift-aware childBusStatus IDs, Helper Co-Marking, 120-Student Buses & busLive Status Codes)

CONTEXT (already live in Main App / firestore.rules via TASK D7a):
1) childBusStatus doc IDs now support {childKey}_{yyyyMMdd}_M (when shift == "MORNING") and {childKey}_{yyyyMMdd}_E (when shift == "EVENING"), alongside legacy {childKey}_{yyyyMMdd}. Shift tag is enforced by rules: _M <-> MORNING, _E <-> EVENING.
2) Any active linked DRIVER or HELPER on the same ACTIVE bus (me() in busSummaries/{busKey}.driverUids) can now update a childBusStatus doc created by their bus teammate — provided `driverUid` is NOT modified on update (only the 7 mutable keys change: status, boardedAtMs, boardedStopOrder, droppedAtMs, droppedStopOrder, updatedAtMs, serverTime).
3) busSummaries/{busKey}.childKeys and busTrips counts (boardedCount, droppedCount, absentCount) now allow up to 120 students per bus.
4) busLive/{busKey} now supports optional zero-PII enums:
   - statusCode: "RUNNING" | "DELAYED" | "BREAKDOWN" | "ARRIVED" (while status == "RUNNING"), or "ENDED" (when status == "ENDED")
   - statusNoteCode: "TRAFFIC" | "TYRE" | "ENGINE" | "OTHER" (allowed ONLY while status == "RUNNING"; MUST be omitted/stripped on ENDED!)
   - ENDED doc may be either the legacy 10-key shape or the 11-key shape (with statusCode = "ENDED", zero lat/lng/accuracyM/telemetry/statusNoteCode).

IMPLEMENTATION REQUIREMENTS:
1. Boarding doc ID writer & listener:
   - Build IDs via `{childKey}_{yyyyMMdd}_M` when active trip shift == MORNING and `{childKey}_{yyyyMMdd}_E` when shift == EVENING (stop writing un-suffixed `{childKey}_{yyyyMMdd}` for new trips).
   - Keep query `.whereEqualTo("busKey", busKey).whereEqualTo("date", todayIso)` (now naturally returns separate Morning & Evening docs for the same child, filtered client-side by `shift == activeTrip.shift` plus fallback display of any un-suffixed legacy doc).
2. Helper co-marking UX & update payload:
   - Allow active linked HELPER and DRIVER crew to both mark/update/undo boarding marks for their bus without rejecting updates where `existing.driverUid != currentUid`.
   - On update, send ONLY the 7 mutable fields (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`); never rewrite `driverUid`, `shift`, `tripId`, `expireAtMs`, or `expireAt`.
3. Roster & Trip counts up to 120:
   - Remove any hardcoded `60` student cap assertions in Driver roster display and trip summary builder (`0..120`); warn gracefully only if `childKeysTruncated == true`.
4. Live Status & Delay/Breakdown controls (`busLive`):
   - Add an in-trip quick status selector for active DRIVER/HELPER: Normal (`RUNNING`), Delayed (`DELAYED` + optional reason `TRAFFIC` / `OTHER`), Breakdown (`BREAKDOWN` + optional reason `TYRE` / `ENGINE` / `OTHER`), Arrived (`ARRIVED`). Never add free-text inputs (zero PII).
   - When ending a trip (`status = "ENDED"`), explicitly omit `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop`, and `statusNoteCode`, writing the 11-key payload with `statusCode = "ENDED"` (or omit `statusCode` if unchanged).
5. Privacy, UI & Tests:
   - Keep all zero-PII rules, existing offline queue & `DriverLinkHealth` checks intact.
   - Add unit + Robolectric/emulator tests covering MORNING (`_M`) + EVENING (`_E`) dual marks on the same child & date, HELPER co-updating a DRIVER-created doc, 120-student trip count submission, and `busLive` DELAYED/BREAKDOWN -> ENDED payload cleanup.
```

### Verification Checklist for `T9`
- [ ] Same child can be marked `BOARDED -> DROPPED` in Morning (`{childKey}_{yyyyMMdd}_M`) AND `BOARDED -> DROPPED` in Evening (`{childKey}_{yyyyMMdd}_E`) on the same IST date.
- [ ] `HELPER` updates a doc originally created by `DRIVER` without touching `driverUid` or immutable fields.
- [ ] Trip summary with `> 60` (`<= 120`) boarded/dropped/absent counts writes cleanly.
- [ ] `busLive` transitions (`RUNNING -> DELAYED(TRAFFIC) -> BREAKDOWN(ENGINE) -> ENDED`) clear `statusNoteCode` & GPS keys completely on `ENDED`.

---

## 2. TASK P-bus — Parent App (`com.vivek.schoolparent`): Dual-Read Shift Boarding & Live Bus Status Codes

> Copy-paste this prompt into the Parent App repository task:

```text
TASK P-bus — Parent App: Adopt Bus Contract v1.1 (Morning + Evening Boarding Cards & busLive Delay/Breakdown Status Banners)

CONTEXT (already live in Main App / firestore.rules via TASK D7a):
1) childBusStatus rules accept single-doc `get` (missing-doc "Waiting" included!) for BOTH:
   - v1.1 shift docs: `organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}_M` (MORNING) and `..._{yyyyMMdd}_E` (EVENING)
   - legacy v1 doc: `organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}`
   (`list` remains strictly DENIED; missing doc returns `exists == false` cleanly with 0 permission errors.)
2) `busLive/{busKey}` now exposes optional zero-PII enums when authorized via `busViewers/{busKey}`:
   - `statusCode`: "RUNNING" | "DELAYED" | "BREAKDOWN" | "ARRIVED" | "ENDED"
   - `statusNoteCode`: "TRAFFIC" | "TYRE" | "ENGINE" | "OTHER" (only while running)

IMPLEMENTATION REQUIREMENTS:
1. Shift-aware `childBusStatus` point reads (no `list` queries!):
   - For today's IST `yyyyMMdd`, point-`get` `{childKey}_{yyyyMMdd}_M` and `{childKey}_{yyyyMMdd}_E` based on the child's assigned `transport.shift` (`MORNING` -> `_M`, `EVENING` -> `_E`, `BOTH` -> fetch both `_M` and `_E`).
   - Backward-compatible fallback during transition: if neither `_M` nor `_E` exists (older Transport app), also point-`get` legacy `{childKey}_{yyyyMMdd}` and slot it under its `doc.shift` (`MORNING` vs `EVENING`). Treat `exists == false` on any valid ID as "Waiting for bus" (never treat missing doc as an error).
2. UI for Morning & Evening status + Live delay/breakdown banner:
   - Show distinct **Morning Pickup** and **Afternoon Drop** boarding chips/cards on the child's Transport screen (Hindi + English single-language matching Settings language).
   - Parse `busLive.statusCode` and `busLive.statusNoteCode` defensively (unknown enum values fail gracefully to `null`) and show clear status banners on the bus card / live tracker:
     - `DELAYED` + `TRAFFIC`/`OTHER` (warning banner)
     - `BREAKDOWN` + `TYRE`/`ENGINE`/`OTHER` (alert banner)
     - `ARRIVED` (positive banner)
     - `ENDED` (trip completed badge; stop relying on live coords)
3. Tests:
   - Add domain parser + UI tests for `_M`/`_E` dual-shift cards, legacy `{childKey}_{yyyyMMdd}` fallback, missing-doc "Waiting" handling, and all `statusCode` / `statusNoteCode` badge states (plus unknown enum safety).
```

### Verification Checklist for `P-bus`
- [ ] Point `get()`s only (`0` `list` queries on `childBusStatus`, `busLive`, or `busRoutes`).
- [ ] Missing `_M`/`_E`/legacy docs render "Waiting" with zero error banners.
- [ ] Child with `shift == "BOTH"` displays separate Morning and Evening statuses on the same date.
- [ ] `DELAYED`/`BREAKDOWN`/`ARRIVED`/`ENDED` banners + `TRAFFIC`/`TYRE`/`ENGINE`/`OTHER` notes localize cleanly and ignore unknown future codes safely.
