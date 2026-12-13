# Driver Data Contract v1 (`busSummaries` & `driverLinkCodes`)

> **Status:** Active (Main App Staff-Side Writer — TASK M10)
> **Scope:** Main App (`School Report Card`) publishing + Firestore security rules & collection-group index for the future read-only Transport (Driver) App.
> **Non-Goals (M10):** No GPS, no live location tracking, no student boarding/attendance writes by drivers, no Cloud Functions (Blaze disabled), and **zero changes** to `childSummaries` / `parentLinkCodes` (`PARENT_DATA_CONTRACT_V1.md`).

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

### 2.2 Nested Structures & Hard Caps

- **`routes`** (`0..2` entries per bus summary):
  - `routeName`: `String` (`1..80` chars)
  - `shift`: `"MORNING" | "EVENING" | "BOTH"`
  - `stops`: `List<Map>` (bus-wide total across all routes **≤ 40 stops**, `MAX_STOPS_PER_BUS = 40`)
- **`stops[]`**:
  - `order`: `Int` (1-based stop sequence in exact route stop order)
  - `stopName`: `String` (`1..80` chars)
  - `plannedTime`: `String` (`HH:mm` normalized when parsable, else `""`)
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
   `phone`, `mobile`, `secondMobile`, `driverPhone`, `conductorPhone`, `guardianPhone`, `guardianMobile`, `guardianName`, `fatherName`, `motherName`, `address`, `aadhaar`, `aadhaarLast4`, `pan`, `driverLicenceNo`, `licenceNo`, `licenseNo`, `documentNumber`, `photoBase64`, `fees`, `totalDue`, `marks`, `results`, `attendance`, `remarks`, `salary`, `staffPhone`.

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
