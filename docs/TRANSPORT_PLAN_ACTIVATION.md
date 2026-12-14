# Transport Plan Manual Activation Playbook (Firebase Console)

> **Audience:** App Owner (Vivek)
> **Security Rule Guarantee:** **No client** (not even a school Owner) can `create`, `update`, or `delete` `organisations/{orgId}/transportPlan/current` (only full org teardown deletes it after the org document is deleted). Only the Firebase Console / Admin SDK can activate, extend, or cancel a school's Transport Plan.

---

## 1. Where School Requests Arrive

When a school Owner opens **Transport → Choose Plan** in the main School Report Card app and taps **Submit Request**, the app writes a single document:

```
organisations/{orgId}/transportPlanRequests/current
```

Fields visible in Firebase Console:
- `schemaVersion`: `1`
- `requestedBusSlots`: `0..10` (integer)
- `requestedVanSlots`: `0..10` (integer)
- `months`: `1`, `3`, `6`, or `12` (integer)
- `contactPhone`: owner's WhatsApp / phone number (`1..20` digits / `+`)
- `note`: optional message (`0..200` chars)
- `orgName`: school / organisation display name
- `ownerName`: owner's display name
- `status`: `"requested"`
- `createdAtMs`, `updatedAtMs`: epoch milliseconds

*(Tip: In Firebase Console → Firestore Database → Query collection group `transportPlanRequests` where `status == "requested"` to list all schools waiting for activation.)*

---

## 2. How to Activate a Plan (Step-by-Step)

1. Confirm the requested `busSlots`, `vanSlots`, and `months` with the school owner via `contactPhone` and collect payment (UPI / bank transfer).
2. Compute `validUntilMs` in **epoch milliseconds** (UTC ms):
   - Quick formula in browser DevTools Console or Node:
     ```js
     // 1 month (30 days) from now:
     Date.now() + 30 * 24 * 60 * 60 * 1000
     // Or exact calendar date end-of-day IST (23:59:59 IST = 18:29:59 UTC):
     Date.parse("2027-01-31T18:29:59Z")
     ```
3. In Firebase Console → **Firestore Database**, navigate to:
   ```
   organisations / {orgId} / transportPlan
   ```
4. Click **Add document** (or open existing document) with **Document ID = `current`** (exact lowercase!).
5. Set the exact fields below (types matter — use `number` for integers/timestamps, `string` for text):

### Ready-to-Paste Example: **2 Bus Slots + 1 Van Slot for 1 Month**

```json
{
  "schemaVersion": 1,
  "busSlots": 2,
  "vanSlots": 1,
  "state": "ACTIVE",
  "validUntilMs": 1800000000000,
  "graceHours": 24,
  "activatedBy": "vivek",
  "note": "UPI ref #123456 - 2 bus + 1 van for 1 month",
  "updatedAtMs": 1797408000000
}
```

### Exact Field Reference (`organisations/{orgId}/transportPlan/current`)

| Field | Firestore Type | Required | Allowed Values |
|---|---|---|---|
| `schemaVersion` | `number` (int) | Yes | `1` |
| `busSlots` | `number` (int) | Yes | `0..10` |
| `vanSlots` | `number` (int) | Yes | `0..10` |
| `state` | `string` | Optional (default `"ACTIVE"`) | `"ACTIVE"` or `"CANCELLED"` (informational flag; validity is driven by `validUntilMs` + `graceHours` & slot counts) |
| `validUntilMs` | `number` (int64) | Yes | Epoch ms when paid validity ends |
| `graceHours` | `number` (int) | Optional (default `24`) | `0..72` (hours after `validUntilMs` before GPS turns off) |
| `activatedBy` | `string` | Optional | e.g. `"vivek"` |
| `note` | `string` | Optional | Internal reference / UPI ref (not shown to drivers) |
| `updatedAtMs` | `number` (int64) | Yes | Current epoch ms (`Date.now()`) |

6. **(Optional cleanup)** Delete `organisations/{orgId}/transportPlanRequests/current` (or leave it — the school owner can also cancel/overwrite it when requesting a renewal or upgrade).
7. **What happens automatically next**:
   - The school's main app receives `transportPlan/current` via its live listener (`observeTransportPlan`).
   - `TransportPlanEngine` recalculates `PAID` / `FREE` / `OVER_LIMIT` across the school's active vehicles.
   - `BusSummaryPublisher` republishes affected `organisations/{orgId}/busSummaries/{busKey}` documents with the updated 8 plan fields (`gpsAllowed`, `adsRequired`, `planTier`, `planValidUntilMs`, `planGraceUntilMs`, `planMessageCode`, etc.).
   - The Transport (Driver) app reads those fields from `busSummaries/{busKey}` and unlocks live GPS + disables ads for `PAID` vehicles.

---

## 3. Extending Validity or Changing Slot Counts

- **Extend validity (renewal)**: Open `organisations/{orgId}/transportPlan/current`, update `validUntilMs` to the new future epoch ms, and set `updatedAtMs = Date.now()`.
  - Tip: If the school renews before expiry, add `months * 30 * 86_400_000` to the existing `validUntilMs` so they don't lose remaining days.
- **Upgrade / downgrade slots**: Update `busSlots` (`0..10`) and/or `vanSlots` (`0..10`) and bump `updatedAtMs`.
  - Downgrading slots automatically demotes the **last-added unpinned** vehicle(s) to `FREE` / `OVER_LIMIT` on the next school app sync.

---

## 4. Cancelling or Pausing a Plan

To immediately revoke paid slots (reverting the school to its free `1 BUS + 1 VAN` allowance):
1. Open `organisations/{orgId}/transportPlan/current`.
2. Set `state = "CANCELLED"`, `busSlots = 0`, `vanSlots = 0`, `validUntilMs = 0`, and `updatedAtMs = Date.now()` (or delete the `current` document from Firebase Console).
   *(Note: If you want paid vehicles to stay active until the end of the already-paid period without renewal, leave `busSlots`/`vanSlots`/`validUntilMs` untouched and only set `state = "CANCELLED"`.)*
3. The main app immediately re-evaluates paid slots and republishes `busSummaries/{busKey}` with `gpsAllowed = false`, `adsRequired = true`.

---

## 5. Updating Display Prices Without an App Release

To change the displayed monthly prices (default `₹99` bus / `₹59` van) across all installs:
1. Open `appConfig/adsConfig` in Firebase Console.
2. Add or edit integer fields:
   - `bus_slot_price_rs`: `1..9999` (default `99`)
   - `van_slot_price_rs`: `1..9999` (default `59`)
3. Values outside `1..9999` are rejected by `firestore.rules` (`z4`) and clamped in the client (`TransportPlanPricingConfig`).
