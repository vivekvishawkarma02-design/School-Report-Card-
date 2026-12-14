# Transport Plan — Per-Vehicle Entitlements (TASK M14)

> **Status:** Active (Main App Staff-Side Engine, UI, Rules & Driver-App Fact Publishing — TASK M14)
> **Additive Guarantee:** Zero changes to existing `SchoolPlanTier`, `subscription/current`, Play Billing, or school-app ads. All `2,422` pre-M14 Firestore differential probes stay **100% identical**.

---

## 1. Vehicle Classification (`BUS` vs `VAN`)

`TransportPlanEngine.classifyVehicleClass(vehicleType: String?)` derives the pricing class deterministically from `TransportRouteRecord.vehicleType` (default `"Bus"`):

- **`VAN`**: when `vehicleType?.trim()?.lowercase(Locale.ROOT)` contains `"van"` **or** `"वैन"`.
  - Examples: `"Van"`, `"van"`, `"  Mini Van  "`, `"School Van"`, `"वैन"`, `"स्कूल वैन"` → `VAN`.
- **`BUS`**: everything else (including empty, blank, `null`, `"Bus"`, `"School Bus"`, `"Tempo Traveller"`, `"Mini Bus"`, `"Auto"`).

---

## 2. Allowance, Paid Slots & Pricing

| Tier | Eligibility | Live GPS (every 2 min) | Driver App Ads | `planTier` | `planMessageCode` |
|---|---|---:|---:|---|---|
| **Paid Slot (`PAID`)** | Covered by an active/in-grace paid slot of that class (`0..10` BUS, `0..10` VAN) | **ON** (`gpsAllowed = true`) | **OFF** (`adsRequired = false`) | `"PAID"` | `""` |
| **Free Allowance (`FREE`)** | Up to **1 BUS + 1 VAN** per organisation beyond paid slots | **OFF** (`gpsAllowed = false`, driver ticks stops manually) | **ON** (`adsRequired = true`) | `"FREE"` | `""` |
| **Over Limit (`OVER_LIMIT`)** | Additional vehicles beyond `(1 free + paidSlots)` of that class | **OFF** (`gpsAllowed = false`, works like FREE) | **ON** (`adsRequired = true`) | `"OVER_LIMIT"` | `"NOT_IN_PLAN"` *(or `"PLAN_EXPIRED"` if an expired paid plan previously held slots for that class)* |

### Display Pricing (Monthly Only)
- **BUS slot**: **₹99 / month** (GST-inclusive display label).
- **VAN slot**: **₹59 / month** (GST-inclusive display label).
- **Remote Config overrides**: `appConfig/adsConfig` optional integer fields `bus_slot_price_rs` and `van_slot_price_rs` (clamped `1..9999`). Play Billing remains the price authority when billing is wired in a later task.
- **Limits**: `0..10` BUS slots and `0..10` VAN slots per organisation (`MAX_PAID_SLOTS_PER_CLASS = 10`).
- **Duration options in request UI**: `1`, `3`, `6`, or `12` months (monthly rate × months; no yearly discount pricing).

---

## 3. Validity & Grace Lifecycle (Evaluated On Device)

No Cloud Functions are used. Entitlements are evaluated deterministically from timestamps in `organisations/{orgId}/transportPlan/current`:

- `validUntilMs`: end of paid validity window (epoch ms).
- `graceHours`: integer `0..72` (default `24`).
- `graceUntilMs = validUntilMs + graceHours * 3_600_000L` (when `validUntilMs > 0`, else `0`).

| State (`TransportPlanLifecycleState`) | Exact Condition | Effective Paid Slots |
|---|---|---|
| `NO_PLAN` | Document absent, or `busSlots == 0 && vanSlots == 0 && validUntilMs == 0` | `0` BUS, `0` VAN |
| `ACTIVE` | `validUntilMs > 0` and `nowMs <= validUntilMs` | `busSlots`, `vanSlots` |
| `IN_GRACE` | `validUntilMs > 0` and `validUntilMs < nowMs <= graceUntilMs` | `busSlots`, `vanSlots` (GPS + ad-free continue seamlessly during grace) |
| `EXPIRED` | `nowMs > graceUntilMs` (or `validUntilMs == 0` with `slots > 0`) | `0` BUS, `0` VAN (demoted vehicles receive `planMessageCode = "PLAN_EXPIRED"`) |

Boundary examples (with `graceHours = 24`, `graceUntilMs = validUntilMs + 86_400_000L`):
- `nowMs == validUntilMs` → **`ACTIVE`**
- `nowMs == validUntilMs + 1` → **`IN_GRACE`**
- `nowMs == graceUntilMs` → **`IN_GRACE`**
- `nowMs == graceUntilMs + 1` → **`EXPIRED`**

---

## 4. Deterministic Slot Allocation & Pinning Order

Only **active** vehicles (`TransportRouteRecord.active == true`) consume paid or free slots. Archiving/deactivating a vehicle frees its slot immediately on re-evaluation.

Within each vehicle class (`BUS` and `VAN` evaluated independently):

1. **Sorting order for Paid Slot assignment**:
   - **Pinned first** (`planPinned == true` before `planPinned == false`, toggled by **Owner only** on `transportRoutes/{id}`).
   - **Oldest created first** (`effectiveCreatedOrderMs` ascending: `createdAtMs` if `> 0`, else `updatedAtMs` if `> 0`, else `Long.MAX_VALUE`).
   - **Deterministic tie-breaker**: `routeId` lexicographical ascending.
2. **Assignment**:
   - First `effectivePaidSlots` vehicles → **`PAID`** (`gpsAllowed = true`, `adsRequired = false`, `planValidUntilMs = plan.validUntilMs`, `planGraceUntilMs = plan.graceUntilMs`, `planMessageCode = ""`).
  - Next `1` vehicle (the free allowance for that class) → **`FREE`** (`gpsAllowed = false`, `adsRequired = true`, `planValidUntilMs = 0`, `planGraceUntilMs = 0`, `planMessageCode = ""`).
  - All remaining vehicles (**LAST ADDED** vehicles) → **`OVER_LIMIT`** (`gpsAllowed = false`, `adsRequired = true`, `planValidUntilMs = 0`, `planGraceUntilMs = 0`, `planMessageCode = "NOT_IN_PLAN"` or `"PLAN_EXPIRED"`).
3. **Overflow Pins**:
   - If the Owner pins more vehicles than `effectivePaidSlots` for a class (e.g. 2 buses pinned when only 1 bus slot is paid), the earliest-created pinned vehicle(s) receive `PAID` and the excess pinned vehicle(s) are flagged in `ignoredPinBusKeys` with a clear Owner warning in UI.

---

## 5. Worked Examples

### Example 1 — 1 Bus, Free Only (`0` paid slots)
- **Setup**: School has 1 active bus (`Bus 1`, created `t = 1000`), no `transportPlan/current` document.
- **Evaluation**:
  - `effectiveBusSlots = 0`, `freeAllowance = 1`.
  - `Bus 1` → **`FREE`**, `gpsAllowed = false`, `adsRequired = true`, `planValidUntilMs = 0`, `planGraceUntilMs = 0`, `planMessageCode = ""`.
- **Result**: Driver app ticks stops manually and shows ads. No over-limit notice.

### Example 2 — 3 Buses + 1 Paid Bus Slot
- **Setup**: Active plan `{ busSlots: 1, vanSlots: 0, state: "ACTIVE", validUntilMs: T_VALID, graceHours: 24 }`, `nowMs < T_VALID`.
  Active buses (none pinned): `Bus A` (created Day 1), `Bus B` (created Day 2), `Bus C` (created Day 3).
- **Evaluation**:
  - `Bus A` (1st, oldest) → **`PAID`** (`gpsAllowed = true`, `adsRequired = false`, `planValidUntilMs = T_VALID`, `planGraceUntilMs = T_VALID + 24h`, `planMessageCode = ""`).
  - `Bus B` (2nd, free allowance) → **`FREE`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = ""`).
  - `Bus C` (3rd, **LAST ADDED**) → **`OVER_LIMIT`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = "NOT_IN_PLAN"`).
- **UI**: `Bus C` shows badge `"Not in plan"` and notice: `"This vehicle is not covered by your plan. Add a slot to enable GPS and remove ads."`

### Example 3 — Expiry & 24-Hour Grace Boundary
- **Setup**: Same 3 buses + 1 paid bus slot (`T_VALID = 1_800_000_000_000L`, `graceHours = 24`, `T_GRACE = 1_800_086_400_000L`).
- **At `nowMs = T_VALID`** (`ACTIVE`): `Bus A = PAID`, `Bus B = FREE`, `Bus C = OVER_LIMIT (NOT_IN_PLAN)`.
- **At `nowMs = T_VALID + 1`** (`IN_GRACE`): `Bus A = PAID` (still has GPS & no ads during grace!), `Bus B = FREE`, `Bus C = OVER_LIMIT (NOT_IN_PLAN)`.
- **At `nowMs = T_GRACE`** (`IN_GRACE`): identical to above.
- **At `nowMs = T_GRACE + 1`** (`EXPIRED`): `effectiveBusSlots` drops to `0`:
  - `Bus A` (oldest) → **`FREE`** (`gpsAllowed = false`, `adsRequired = true`, `planValidUntilMs = 0`, `planGraceUntilMs = 0`, `planMessageCode = "PLAN_EXPIRED"`).
  - `Bus B` → **`OVER_LIMIT`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = "PLAN_EXPIRED"`).
  - `Bus C` → **`OVER_LIMIT`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = "NOT_IN_PLAN"` — was never covered by the 1 paid slot).

### Example 4 — Pinning (`planPinned = true`)
- **Setup**: 3 buses (`Bus A` Day 1, `Bus B` Day 2, `Bus C` Day 3) + 1 active paid bus slot. Owner toggles **"Use paid slot for this vehicle"** (`planPinned = true`) on `Bus C`.
- **Evaluation**:
  - Sorted order: `[Bus C (pinned), Bus A (unpinned, Day 1), Bus B (unpinned, Day 2)]`.
  - `Bus C` → **`PAID`** (`gpsAllowed = true`, `adsRequired = false`, `planMessageCode = ""`).
  - `Bus A` → **`FREE`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = ""`).
  - `Bus B` → **`OVER_LIMIT`** (`gpsAllowed = false`, `adsRequired = true`, `planMessageCode = "NOT_IN_PLAN"`).
- **Hash & Republish**: `BusSummaryPublisher` computes `summaryHash` including the 7 semantic plan fields (excluding `planPublishedAtMs`) and republishes **only** the buses whose entitlement actually changed.

---

## 6. Published `busSummaries/{busKey}` Plan Fields (8 Optional Keys)

Published to the Driver App as flat top-level fields on `organisations/{orgId}/busSummaries/{busKey}` (all 8 present together, or all 8 absent for legacy docs):

| Field | Type | Constraints |
|---|---|---|
| `vehicleClass` | `String` | `"BUS"` or `"VAN"` |
| `planTier` | `String` | `"PAID"`, `"FREE"`, or `"OVER_LIMIT"` |
| `gpsAllowed` | `Boolean` | `true` iff `planTier == "PAID"`, else `false` |
| `adsRequired` | `Boolean` | `false` iff `planTier == "PAID"`, else `true` |
| `planValidUntilMs` | `Long` | `> 0` when `PAID`, strictly `0` when `FREE`/`OVER_LIMIT` |
| `planGraceUntilMs` | `Long` | `>= planValidUntilMs` when `PAID`, strictly `0` when `FREE`/`OVER_LIMIT` |
| `planMessageCode` | `String` | `""`, `"NOT_IN_PLAN"`, or `"PLAN_EXPIRED"` |
| `planPublishedAtMs` | `Long` | Epoch ms (`>= 1577836800000`, `<= request.time + 5 min`); excluded from `summaryHash` |

> **Zero Financial / Contact Leakage:** Prices (`priceRs`, `busSlotPriceRs`, `vanSlotPriceRs`, `monthlyPriceRs`, `totalPriceRs`, `estimatedPriceRs`) and owner `contactPhone` are strictly forbidden inside `busSummaries` (`BusSummaryContract.FORBIDDEN_KEYS`).
