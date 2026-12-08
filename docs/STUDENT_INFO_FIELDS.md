# Student Info Schema (`organisations/{orgId}/studentInfo/{studentId}`)

This document describes the Firestore storage schema and privacy boundaries for extended student information (UDISE+ & office records) introduced in Task 1-KH.

## Collection & Access Rules
- **Path**: `organisations/{orgId}/studentInfo/{studentId}`
- **Read (`get`)**: Staff with `VIEW` or `EDIT` permission on `students` or `studentRegister` scoped to `resource.data.schoolId` (Owner may access any school in the org).
- **List**: Bounded queries with `.whereEqualTo("schoolId", schoolId).limit(50)` + `startAfter` cursor (`0` composite indexes).
- **Write (`create`, `update`)**: Staff with `EDIT` permission on `students` or `studentRegister` scoped to `schoolId`.
- **Delete**: Owner (or org teardown).
- **Home Launch Read Cost**: `0` persistent listeners; documents are fetched lazily when viewing the Complete Info tab, toggling the Register `"UDISE+ info incomplete"` filter, or opening UDISE+ Export.

## Reuse of Core `students` Fields
These core fields remain exclusively in `organisations/{orgId}/schools/{schoolId}/students/{studentId}` (`StudentEntity`) and are NOT duplicated in `studentInfo`:
- `name`, `className`, `section`, `rollNo`, `admNo`
- `dob`, `admissionDate`, `fatherName`, `motherName`
- `mobile`, `secondMobile`, `address`
- `previousSchool`, `siblingGroupId`, `usesTransport`, `transportRouteId`, `transportRouteName`

## Document Structure (5 Group Maps)
Grouping into 5 allowlisted maps keeps all 54 fields well inside Firestore's 1,000 runtime-expression ceiling and enables atomic per-section saves.

### Required Top-Level Metadata
- `studentId` (string, equals doc ID)
- `schoolId` (string, immutable on update)
- `updatedByUid` (string, must equal `request.auth.uid`)
- `updatedAtMs` (int >= 0)
- `createdAt`, `updatedAt` (server timestamps)

### 1. `identityIds`
| Field | Type | Validation / Notes |
| --- | --- | --- |
| `pen` | string | Permanent Education Number (11 digits if non-blank) |
| `apaarId` | string | APAAR / ABC ID (12 digits if non-blank) |
| `aadhaarLast4` | string | Regex `^$\|^[0-9]{4}$` — ONLY last 4 digits allowed |
| `aadhaarOnFile` | boolean | Physical/paper Aadhaar verification flag |
| `birthRegNo` | string | Birth certificate registration number |
| `gender` | string | `""`, `"MALE"`, `"FEMALE"`, `"TRANSGENDER"` |
| `bloodGroup` | string | `""` or standard ABO/Rh (`A+`, `O-`, etc.) |
| `nationality` | string | Default `"Indian"` |
| `motherTongue` | string | Required for UDISE+ completeness |

### 2. `categoryFacilities`
| Field | Type | Validation / Notes |
| --- | --- | --- |
| `socialCategory` | string | `GENERAL`, `OBC`, `SC`, `ST`, `EWS` |
| `minorityGroup` | string | `NONE`, `MUSLIM`, `CHRISTIAN`, `SIKH`, `BUDDHIST`, `JAIN`, `PARSI`, `OTHER` |
| `religion` | string | Free text |
| `bplCard` | boolean | Below Poverty Line beneficiary |
| `bplNumber` | string | Ration / BPL card ID |
| `ewsEligible` | boolean | EWS / Disadvantaged group flag |
| `cwsn` | boolean | Children With Special Needs |
| `disabilityType` | string | Only stored when `cwsn == true` |
| `freeTextbook` | boolean | Free textbook facility received |
| `freeUniform` | boolean | Free uniform facility received |
| `freeTransportFacility` | boolean | Govt/school free transport aid |
| `scholarshipType` | string | Scholarship scheme name |

### 3. `familyBank`
| Field | Type | Validation / Notes |
| --- | --- | --- |
| `guardianName` | string | Legal guardian name if distinct from parents |
| `guardianRelation` | string | Relationship to student |
| `parentEmail` | string | Valid email format if provided |
| `fatherQualification` | string | Highest qualification |
| `fatherOccupation` | string | Occupation |
| `motherQualification` | string | Highest qualification |
| `motherOccupation` | string | Occupation |
| `annualFamilyIncome` | int | `0..1000000000` (INR) |
| `bankAccountHolder` | string | Student/parent account holder name (DBT) |
| `bankName` | string | Bank name |
| `bankAccountNumber` | string | Bank account number (never mirrored to Parent app) |
| `bankIfsc` | string | 11-char IFSC (`^[A-Z]{4}0[A-Z0-9]{6}$` if set) |

### 4. `addressLocation`
| Field | Type | Notes |
| --- | --- | --- |
| `villageOrWard` | string | Village / Ward name |
| `blockOrTaluka` | string | Block / Mandal / Taluka |
| `district` | string | Required for UDISE+ completeness |
| `stateName` | string | State / UT |
| `pincode` | string | 6-digit Indian PIN code (required for UDISE+) |
| `habitation` | string | Habitation / Mohalla |
| `permanentAddress` | string | Alternate/permanent address |

### 5. `previousAcademic`
| Field | Type | Validation / Notes |
| --- | --- | --- |
| `previousClass` | string | Prior class studied |
| `previousResult` | string | Promoted / Passed / Appeared |
| `previousPercentage` | string | Prior class marks/percentage |
| `previousAttendanceDays` | int | `0..366` |
| `tcNumber` | string | Transfer Certificate number |
| `tcDate` | string | Validated date (`yyyy-MM-dd`) |
| `mediumOfInstruction` | string | Medium (English, Hindi, etc.) |
| `streamName` | string | Class 11–12 stream (Science/Commerce/Arts) |

## Strict Privacy & Parent Isolation Guarantees
1. **No full Aadhaar**: Both UI inputs, `StudentInfoValidator.sanitizeAadhaarLast4`, and `firestore.rules` enforce `aadhaarLast4` length `<= 4` (`^$|^[0-9]{4}$`). Full 12-digit Aadhaar numbers are never saved in Firestore or local preferences.
2. **Parent Summary Isolation**: `ChildSummaryEngine` and `ChildSummarySnapshot` never read `studentInfo`. All 48 extended fields and 5 group map keys are explicitly asserted absent by `ParentDataBridgeC1UnitTest`.
3. **Report Card / WhatsApp / Crash Isolation**: Student ID cards, fee receipts, marksheets, report cards, WhatsApp share builders, and `CrashReporter` / `auditLog` never emit bank account details, IFSC, Aadhaar digits, PEN, APAAR, BPL, or income values.
