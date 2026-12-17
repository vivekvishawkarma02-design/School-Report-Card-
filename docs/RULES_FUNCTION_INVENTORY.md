# Firestore Rules Function Inventory (TASK RULES-SLIM-4)

Complete audit of all **379** `function` declarations in `firestore.rules` (baseline commit `8ab871c`, post-M10) before and after **TASK RULES-SLIM-4**.

## Summary Before vs After

| Metric | Before (Baseline) | After RULES-SLIM-4 | After M11–M17 | After TASK D1 | **Current (After TASK D7a)** | Delta vs D1 |
|---|---:|---:|---:|---:|---:|---:|
| Total `function` declarations | `379` | `311` | `349` | `355` | **`355`** | `0` (`<= 360`) |
| `/databases/{database}/documents` (`DB`) scope | `379` | `88` | `88` | `88` | **`88`** | **`0`** (`<= 88` invariant) |
| `/organisations/{O}` (`org`) scope | `0` | `88` | `88` | `99` | **`99`** | **`0`** (`<= 100` limit) |
| Nested / leaf `match` blocks (`76` blocks) | `0` | `135` | `173` | `168` | **`168`** (max `14` in any leaf) | `0` |
| Stripped compiled AST (`check-firestore-rules-size.mjs`) | — | `180,315 B` | `213,566 B` | `198,187 B` | **`199,229 B`** | `+1,042 B` (`15,771 B` under `215 KB` guard) |
| Unused functions | `0` | `0` | `0` | `0` | `0` | `0` |

### Top Scopes (Current — After TASK D1)

| Scope | Functions |
|---|---:|
| `/databases/{database}/documents/organisations/{O}` | `99` |
| `/databases/{database}/documents` | `88` |
| `/databases/{database}/documents/organisations/{O}/{C}/{I}` | `14` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}/students/{I}` | `12` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}` | `11` |
| `/databases/{database}/documents/organisations/{O}/childSummaries/{I}` | `10` |
| `/databases/{database}/documents/organisations/{O}/members/{I}` | `9` |
| `/databases/{database}/documents/organisations/{O}/busSummaries/{I}` | `7` |
| `/databases/{database}/documents/organisations/{O}/cashBookEntries/{I}` | `6` |
| `/databases/{database}/documents/organisations/{O}/childBusStatus/{I}` | `5` |
| `/databases/{database}/documents/organisations/{O}/busLive/{I}` | `4` |
| `/databases/{database}/documents/organisations/{O}/busRoutes/{I}` | `4` |
| `/databases/{database}/documents/organisations/{O}/schools/{S}/marks/{I}` | `4` |
| `/databases/{database}/documents/appConfig/{I}` | `3` |
| `/databases/{database}/documents/organisations/{O}/feeReceipts/{I}` *(Task D1: +`C1c` dynamic concession cap)* | `3` |
| `/databases/{database}/documents/organisations/{O}/busViewers/{I}` *(M11)* | `3` |
| `/databases/{database}/documents/organisations/{O}/parentMeetings/{I}` | `3` |
| `/databases/{database}/documents/organisations/{O}/studentInfo/{I}` | `3` |
| 16 collections with 2 functions each | `2` each (`32`) |
| 36 collections with 1 function each *(incl. M13 `driverLinkCodes/{I}`: `I9`, M14 `transportPlanRequests/{I}`: `M1`)* | `1` each (`36`) |

---

## Full 379-Function Inventory

Path shorthand: `DB` = `/databases/{database}/documents`, `org` = `/databases/{database}/documents/organisations/{O}`.
Columns: `#`, `Function`, `Lines`, `Bytes` (source), `Calls` (direct call sites), `Matches` (distinct `match` blocks reaching it transitively), `Match Blocks`, `Classification`, `Action`.

| # | Function | Lines | Bytes | Calls | Matches | Match Blocks | Classification | Action |
|---:|---|---:|---:|---:|---:|---|---|---|
| 1 | `h4(a)` | 1 | 38 | 6 | 4 | org/members/{I}, org/salaryMonthlyRecords/{I} (+2 more) | Micro-wrapper | Inline |
| 2 | `s(a)` | 1 | 35 | 24 | 11 | org/members/{I}, org/inviteCodes/{I} (+9 more) | Shared (DB) | Keep DB |
| 3 | `b7(a)` | 1 | 35 | 13 | 8 | org/{C}/{I}, org/studentAttendance/{I} (+6 more) | Shared (DB) | Keep DB |
| 4 | `h5(a)` | 1 | 41 | 6 | 4 | org, org/members/{I} (+2 more) | Micro-wrapper | Inline |
| 5 | `j1(a)` | 1 | 35 | 8 | 4 | org, org/members/{I} (+2 more) | Micro-wrapper | Inline |
| 6 | `U(a, b)` | 1 | 42 | 29 | 39 | /users/{I}, /orgCodes/{I} (+37 more) | Shared (DB) | Keep DB |
| 7 | `y0(a, b)` | 1 | 43 | 1 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Micro-wrapper | Inline |
| 8 | `c5(a)` | 1 | 39 | 12 | 10 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} (+8 more) | Shared (DB) | Keep DB |
| 9 | `j2()` | 1 | 38 | 5 | 2 | org/members/{I}, org/inviteCodes/{I} | Micro-wrapper | Inline |
| 10 | `c9(a, b)` | 1 | 45 | 11 | 11 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} (+9 more) | Shared (Org) | Move -> `org` |
| 11 | `l0(a, b)` | 1 | 40 | 4 | 4 | /users/{I}, org/members/{I} (+2 more) | Micro-wrapper | Inline |
| 12 | `G(a)` | 1 | 34 | 50 | 24 | /users/{I}, /orgCodes/{I} (+22 more) | Shared (DB) | Keep DB |
| 13 | `o(a)` | 1 | 33 | 24 | 14 | org/members/{I}, org/joinRequests/{I} (+12 more) | Shared (DB) | Keep DB |
| 14 | `c6(a)` | 1 | 33 | 13 | 11 | org/teacherLeaves/{I}, org/feeReceipts/{I} (+9 more) | Shared (DB) | Keep DB |
| 15 | `d0(a)` | 1 | 36 | 11 | 8 | org/members/{I}, org/staffSalaryProfiles/{I} (+6 more) | Shared (DB) | Keep DB |
| 16 | `g0(a)` | 1 | 40 | 7 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 17 | `f1(a)` | 1 | 39 | 8 | 2 | org/members/{I}, org/{C}/{I} | Micro-wrapper | Inline |
| 18 | `f2(a)` | 1 | 40 | 9 | 6 | org/cashBookEntries/{I}, org/studentRemarks/{I} (+4 more) | Shared (DB) | Keep DB |
| 19 | `h6(a)` | 1 | 43 | 6 | 6 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+4 more) | Micro-wrapper | Inline |
| 20 | `R(a, b)` | 1 | 38 | 35 | 14 | org, org/members/{I} (+12 more) | Shared (DB) | Keep DB |
| 21 | `l1(a)` | 1 | 32 | 4 | 6 | org/{C}/{I}, org/childSummaries/{I} (+4 more) | Micro-wrapper | Inline |
| 22 | `y1(a, b, c)` | 1 | 71 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 23 | `s1(a, b, c)` | 1 | 53 | 2 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 24 | `s2(a)` | 1 | 88 | 2 | 2 | org/cashBookEntries/{I}, org/cashBookAuditLogs/{I} | Shared (Org) | Move -> `org` |
| 25 | `o6(a)` | 1 | 62 | 3 | 3 | org/studentRemarks/{I}, org/parentMeetings/{I}, org/visitorEntries/{I} | Micro-wrapper | Inline |
| 26 | `o7(a)` | 1 | 51 | 3 | 7 | org/schoolCalendars/{I}, org/curriculumPlans/{I} (+5 more) | Micro-wrapper | Inline |
| 27 | `d6(a)` | 1 | 43 | 10 | 8 | org/{C}/{I}, org/cashBookEntries/{I} (+6 more) | Micro-wrapper | Inline |
| 28 | `e5(a)` | 1 | 41 | 9 | 8 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+6 more) | Micro-wrapper | Inline |
| 29 | `o8(a, b)` | 1 | 46 | 3 | 2 | org/privacyProfile/{S}, org/retentionSettings/{S} | Micro-wrapper | Inline |
| 30 | `o9(a, b)` | 1 | 46 | 3 | 3 | org/schools/{S}, org/privacyProfile/{S}, org/curriculumSettings/{S} | Micro-wrapper | Inline |
| 31 | `s3(a, b)` | 1 | 54 | 2 | 26 | /users/{I}, /orgCodes/{I} (+24 more) | Micro-wrapper | Inline |
| 32 | `s4(a, c)` | 1 | 73 | 2 | 2 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 33 | `g1(a)` | 1 | 45 | 7 | 3 | org/teachers/{I}, org/{C}/{I}, org/teacherLeaves/{I} | Micro-wrapper | Inline |
| 34 | `h7(a)` | 1 | 42 | 6 | 4 | org/members/{I}, org/joinRequests/{I} (+2 more) | Micro-wrapper | Inline |
| 35 | `h8(a)` | 1 | 44 | 6 | 5 | org, org/schools/{S} (+3 more) | Micro-wrapper | Inline |
| 36 | `l2(a)` | 1 | 44 | 4 | 2 | org/schools/{S}, org/teachers/{I} | Micro-wrapper | Inline |
| 37 | `l3(a)` | 1 | 44 | 4 | 3 | org/{C}/{I}, org/teacherLeaves/{I}, org/curriculumPlans/{I} | Micro-wrapper | Inline |
| 38 | `p0(a, b)` | 1 | 53 | 3 | 2 | org/schools/{S}/coScholastic/{I}, org/schools/{S}/termInfo/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 39 | `h9(a)` | 1 | 37 | 6 | 6 | org/members/{I}, org/joinRequests/{I} (+4 more) | Micro-wrapper | Inline |
| 40 | `s5(a)` | 1 | 75 | 2 | 2 | org/studentAttendance/{I}, org/studentAttendanceEditLogs/{I} | Shared (Org) | Move -> `org` |
| 41 | `a7(a)` | 1 | 38 | 17 | 15 | org, org/members/{I} (+13 more) | Shared (DB) | Keep DB |
| 42 | `f3(a)` | 1 | 43 | 8 | 5 | org, org/members/{I} (+3 more) | Shared (DB) | Keep DB |
| 43 | `e6(a)` | 1 | 37 | 9 | 8 | org/studentAttendance/{I}, org/studentAttendanceEditLogs/{I} (+6 more) | Shared (Org) | Move -> `org` |
| 44 | `l4(a)` | 1 | 37 | 2 | 2 | org/studentAttendanceEditLogs/{I}, org/feeStructures/{I} | Micro-wrapper | Inline |
| 45 | `l5()` | 1 | 39 | 4 | 4 | org/schools/{S}/termInfo/{I}, org/studentInfo/{I} (+2 more) | Micro-wrapper | Inline |
| 46 | `l6()` | 1 | 42 | 4 | 3 | org/inviteCodes/{I}, org/savedRoles/{I}, org/parentMeetings/{I} | Micro-wrapper | Inline |
| 47 | `l7(a)` | 1 | 41 | 4 | 4 | org/{C}/{I}, org/salaryRuleConfigs/{I} (+2 more) | Micro-wrapper | Inline |
| 48 | `s6(a, b)` | 1 | 58 | 2 | 2 | org/curriculumPlans/{I}, org/curriculumTemplates/{I} | Micro-wrapper | Inline |
| 49 | `F()` | 1 | 41 | 54 | 47 | /users/{I}, /orgCodes/{I} (+45 more) | Shared (DB) | Keep DB |
| 50 | `f4()` | 1 | 49 | 9 | 7 | org/studentAttendance/{I}, org/subscription/{I} (+5 more) | Shared (DB) | Keep DB |
| 51 | `g2(a)` | 1 | 48 | 7 | 28 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+26 more) | Micro-wrapper | Inline |
| 52 | `i0(a, b, c)` | 1 | 54 | 6 | 7 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} (+5 more) | Shared (DB) | Keep DB |
| 53 | `W(a, d, b)` | 1 | 49 | 28 | 48 | org/schools/{S}, org/schools/{S}/students/{I} (+46 more) | Shared (Org) | Move -> `org` |
| 54 | `d7(a, d)` | 1 | 59 | 10 | 57 | org, org/members/{I} (+55 more) | Shared (Org) | Move -> `org` |
| 55 | `l8(a)` | 1 | 79 | 4 | 2 | org/cashBookEntries/{I}, org/cashBookAuditLogs/{I} | Shared (Org) | Move -> `org` |
| 56 | `p1(a)` | 1 | 85 | 3 | 3 | org/members/{I}, org/auditLog/{I}, org/schools/{S} | Shared (DB) | Keep DB |
| 57 | `s7(a)` | 1 | 116 | 2 | 1 | org/classDiaryEntries/{I} | Local (1 match) | Move -> `org/classDiaryEntries/{I}` |
| 58 | `s8(a, b)` | 1 | 124 | 2 | 2 | org/libraryBooks/{I}, org/libraryLoans/{I} | Shared (Org) | Move -> `org` |
| 59 | `s9(a, b)` | 1 | 76 | 2 | 2 | org/dataRequests/{I}, org/incidentLog/{I} | Micro-wrapper | Inline |
| 60 | `t0(a)` | 1 | 101 | 2 | 2 | org/cashBookEntries/{I}, org/cashBookAuditLogs/{I} | Shared (Org) | Move -> `org` |
| 61 | `a9()` | 1 | 46 | 17 | 67 | /users/{I}, /orgCodes/{I} (+65 more) | Shared (DB) | Keep DB |
| 62 | `p()` | 1 | 41 | 26 | 66 | /users/{I}, /orgCodes/{I} (+64 more) | Shared (DB) | Keep DB |
| 63 | `A()` | 1 | 46 | 187 | 65 | /users/{I}, /orgCodes/{I} (+63 more) | Shared (DB) | Keep DB |
| 64 | `E()` | 1 | 38 | 89 | 58 | /users/{I}, /orgCodes/{I} (+56 more) | Shared (DB) | Keep DB |
| 65 | `M(a, b)` | 1 | 57 | 42 | 46 | org, org/members/{I} (+44 more) | Shared (DB) | Keep DB |
| 66 | `H(a, b, c)` | 1 | 77 | 50 | 63 | /users/{I}, /orgCodes/{I} (+61 more) | Shared (DB) | Keep DB |
| 67 | `N(a)` | 1 | 44 | 35 | 44 | org, org/schools/{S}/markEditLogs/{I} (+42 more) | Shared (DB) | Keep DB |
| 68 | `f5(a)` | 1 | 45 | 8 | 9 | org/members/{I}, org/feeReceipts/{I} (+7 more) | Shared (DB) | Keep DB |
| 69 | `T(a, b, c)` | 1 | 60 | 39 | 29 | org, org/members/{I} (+27 more) | Shared (DB) | Keep DB |
| 70 | `t(a, b)` | 1 | 55 | 34 | 24 | /users/{I}, org/members/{I} (+22 more) | Shared (DB) | Keep DB |
| 71 | `t1(a, b, c)` | 1 | 76 | 2 | 2 | org/studentAttendanceEditLogs/{I}, org/feeReceipts/{I} | Micro-wrapper | Inline |
| 72 | `b1(a, b)` | 1 | 55 | 17 | 14 | org/{C}/{I}, org/studentAttendance/{I} (+12 more) | Shared (DB) | Keep DB |
| 73 | `w(a, b, c, d)` | 1 | 59 | 21 | 9 | org/schools/{S}/markEditLogs/{I}, org/{C}/{I} (+7 more) | Shared (DB) | Keep DB |
| 74 | `l9(a, b, c, d, e)` | 1 | 77 | 4 | 2 | org/schoolCertificates/{I}, org/privacyProfile/{S} | Micro-wrapper | Inline |
| 75 | `m0(a, b, c, d, e)` | 1 | 69 | 4 | 3 | org/savedRoles/{I}, org/{C}/{I}, org/examInvigilatorDuties/{I} | Micro-wrapper | Inline |
| 76 | `b8(a)` | 1 | 39 | 13 | 28 | org/members/{I}, org/joinRequests/{I} (+26 more) | Shared (DB) | Keep DB |
| 77 | `g3(a)` | 1 | 38 | 9 | 7 | org/{C}/{I}, org/cashBookEntries/{I} (+5 more) | Shared (DB) | Keep DB |
| 78 | `p2(a)` | 1 | 38 | 3 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 79 | `t2(a)` | 1 | 38 | 2 | 2 | org/curriculumPlans/{I}, org/libraryLoans/{I} | Micro-wrapper | Inline |
| 80 | `p3(a)` | 1 | 35 | 3 | 3 | org/studentRemarks/{I}, org/busSummaries/{I}, org/dataRequests/{I} | Micro-wrapper | Inline |
| 81 | `g4(a)` | 1 | 36 | 7 | 19 | org/schools/{S}/markEditLogs/{I}, org/{C}/{I} (+17 more) | Micro-wrapper | Inline |
| 82 | `b9(a)` | 1 | 36 | 13 | 15 | org/inviteCodes/{I}, org/auditLog/{I} (+13 more) | Shared (DB) | Keep DB |
| 83 | `j3(a)` | 1 | 36 | 5 | 4 | org/{C}/{I}, org/cashBookAuditLogs/{I} (+2 more) | Micro-wrapper | Inline |
| 84 | `g5(a, b, c)` | 1 | 61 | 7 | 9 | org, org/{C}/{I} (+7 more) | Shared (DB) | Keep DB |
| 85 | `m1(a, b, c, d)` | 1 | 63 | 4 | 4 | org/{C}/{I}, org/staffSalaryProfiles/{I} (+2 more) | Micro-wrapper | Inline |
| 86 | `i1(a, b, c)` | 1 | 51 | 6 | 6 | org/{C}/{I}, org/feeReceipts/{I} (+4 more) | Shared (DB) | Keep DB |
| 87 | `i2(a, b, c, d, e)` | 1 | 79 | 6 | 3 | org/{C}/{I}, org/salaryMonthlyRecords/{I}, org/sessionTransitions/{I} | Shared (DB) | Keep DB |
| 88 | `b3(a, b, c, d, e)` | 1 | 69 | 14 | 9 | org/schools/{S}/termInfo/{I}, org/teachers/{I} (+7 more) | Shared (DB) | Keep DB |
| 89 | `p4(a, b, c, d)` | 1 | 60 | 3 | 3 | org/schoolCalendars/{I}, org/salaryRuleConfigs/{I}, org/staffSalaryProfiles/{I} | Micro-wrapper | Inline |
| 90 | `t3(a, b, c, d)` | 1 | 62 | 2 | 2 | org/feeStructures/{I}, org/sessionTransitions/{I} | Micro-wrapper | Inline |
| 91 | `j4(a, b, c)` | 1 | 60 | 5 | 5 | org/{C}/{I}, org/birthdayWishes/{I} (+3 more) | Shared (DB) | Keep DB |
| 92 | `e7(a, b, c)` | 1 | 53 | 9 | 7 | org/{C}/{I}, org/teacherLeaves/{I} (+5 more) | Shared (DB) | Keep DB |
| 93 | `j5(a, b, c)` | 1 | 60 | 5 | 3 | org/{C}/{I}, org/teacherLeaves/{I}, org/sessionTransitions/{I} | Shared (DB) | Keep DB |
| 94 | `v(a, b, c, d, e)` | 1 | 62 | 22 | 15 | org, org/joinRequests/{I} (+13 more) | Shared (DB) | Keep DB |
| 95 | `d8(a, b, c, d, e, f, g)` | 1 | 75 | 10 | 6 | org/schools/{S}, org/schools/{S}/termInfo/{I} (+4 more) | Shared (DB) | Keep DB |
| 96 | `x(a, b, c, d, e)` | 1 | 68 | 21 | 15 | /users/{I}, org/auditLog/{I} (+13 more) | Shared (DB) | Keep DB |
| 97 | `m2(a, b, c, d, e, f, g)` | 1 | 78 | 4 | 3 | org/{C}/{I}, org/cashBookAuditLogs/{I}, org/examInvigilatorDuties/{I} | Micro-wrapper | Inline |
| 98 | `d9(a, b, c, d, e, f, g)` | 1 | 75 | 10 | 8 | /orgCodes/{I}, org (+6 more) | Shared (DB) | Keep DB |
| 99 | `j6(a, b, c, d, e)` | 1 | 63 | 5 | 7 | org, org/members/{I} (+5 more) | Micro-wrapper | Inline |
| 100 | `m3(a, b, c, d, e, f, g)` | 1 | 76 | 4 | 4 | org/members/{I}, org/joinRequests/{I} (+2 more) | Micro-wrapper | Inline |
| 101 | `g6(a, b, c, d, e, f, g)` | 1 | 75 | 7 | 4 | org/members/{I}, org/{C}/{I} (+2 more) | Shared (DB) | Keep DB |
| 102 | `m4(a, b, c, d, e)` | 1 | 63 | 4 | 4 | /users/{I}, org/schools/{S} (+2 more) | Micro-wrapper | Inline |
| 103 | `m5(a, b, c, d, e)` | 1 | 65 | 4 | 3 | org/teachers/{I}, org/{C}/{I}, org/teacherScopes/{I} | Micro-wrapper | Inline |
| 104 | `m6(a, b, c, d, e)` | 1 | 65 | 4 | 3 | org/feeStructures/{I}, org/feePolicy/{S}, org/libraryBooks/{I} | Micro-wrapper | Inline |
| 105 | `d1(a, b)` | 1 | 49 | 11 | 7 | org/{C}/{I}, org/childSummaries/{I} (+5 more) | Shared (Org) | Move -> `org` |
| 106 | `a8()` | 1 | 37 | 17 | 10 | org/{C}/{I}, org/feePolicy/{S} (+8 more) | Shared (Org) | Move -> `org` |
| 107 | `t4(a, b, c, d)` | 1 | 62 | 2 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 108 | `b4(a, b, c)` | 1 | 65 | 14 | 15 | org, org/members/{I} (+13 more) | Shared (DB) | Keep DB |
| 109 | `e0(a)` | 1 | 46 | 10 | 14 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} (+12 more) | Shared (Org) | Move -> `org` |
| 110 | `p5()` | 1 | 38 | 3 | 2 | org/{C}/{I}, org/studentAttendance/{I} | Micro-wrapper | Inline |
| 111 | `f6(a)` | 1 | 72 | 8 | 12 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} (+10 more) | Shared (Org) | Move -> `org` |
| 112 | `X(a, b, c)` | 1 | 81 | 21 | 17 | org, org/members/{I} (+15 more) | Shared (DB) | Keep DB |
| 113 | `b5(a, b, c, d)` | 1 | 88 | 12 | 7 | org/schools/{S}, org/schools/{S}/students/{I} (+5 more) | Shared (DB) | Keep DB |
| 114 | `c7(a, b)` | 1 | 55 | 12 | 8 | org, org/members/{I} (+6 more) | Shared (DB) | Keep DB |
| 115 | `i3(a, b)` | 1 | 86 | 6 | 5 | org/members/{I}, org/inviteCodes/{I} (+3 more) | Shared (DB) | Keep DB |
| 116 | `m7(a, b, c)` | 1 | 79 | 2 | 2 | org/schools/{S}, org/feeReceipts/{I} | Micro-wrapper | Inline |
| 117 | `j7(a, b, c)` | 1 | 57 | 5 | 3 | org/members/{I}, org/schools/{S}, org/teacherScopes/{I} | Micro-wrapper | Inline |
| 118 | `m8(a, b, c, d)` | 1 | 60 | 4 | 2 | org/members/{I}, org/{C}/{I} | Micro-wrapper | Inline |
| 119 | `m9(a, b, c, d)` | 1 | 68 | 4 | 2 | org/schools/{S}, /appConfig/{I} | Micro-wrapper | Inline |
| 120 | `p6(a, b, c, d, e)` | 1 | 71 | 3 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 121 | `i4(a, b, c)` | 1 | 80 | 2 | 2 | org/schools/{S}, org/{C}/{I} | Micro-wrapper | Inline |
| 122 | `n0(a)` | 1 | 91 | 4 | 5 | org/studentDocuments/{I}, org/privacyProfile/{S} (+3 more) | Shared (DB) | Keep DB |
| 123 | `n1(a, b, c)` | 1 | 84 | 4 | 3 | org, org/members/{I}, org/{C}/{I} | Shared (DB) | Keep DB |
| 124 | `g7(a, b, c)` | 1 | 68 | 7 | 10 | org/joinRequests/{I}, org/schools/{S} (+8 more) | Shared (DB) | Keep DB |
| 125 | `j8(a, b, c, d)` | 1 | 66 | 5 | 8 | org/joinRequests/{I}, org/schools/{S} (+6 more) | Shared (DB) | Keep DB |
| 126 | `i5(a, b, c, d, e, f)` | 1 | 70 | 5 | 4 | org/schools/{S}, org/{C}/{I} (+2 more) | Shared (DB) | Keep DB |
| 127 | `c8(a)` | 1 | 50 | 12 | 26 | /users/{I}, /orgCodes/{I} (+24 more) | Shared (DB) | Keep DB |
| 128 | `y(a)` | 1 | 53 | 20 | 11 | /users/{I}, org (+9 more) | Shared (DB) | Keep DB |
| 129 | `j9(a)` | 1 | 45 | 5 | 5 | org/studentAttendance/{I}, org/feeStructures/{I} (+3 more) | Shared (DB) | Keep DB |
| 130 | `V()` | 1 | 37 | 33 | 38 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+36 more) | Shared (Org) | Move -> `org` |
| 131 | `J()` | 1 | 37 | 49 | 40 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+38 more) | Shared (Org) | Move -> `org` |
| 132 | `f7()` | 1 | 36 | 8 | 25 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+23 more) | Shared (Org) | Move -> `org` |
| 133 | `z(a)` | 1 | 73 | 21 | 62 | /orgCodes/{I}, org (+60 more) | Shared (DB) | Keep DB |
| 134 | `Y(a)` | 1 | 39 | 25 | 16 | org/{C}/{I}, org/cashBookEntries/{I} (+14 more) | Shared (Org) | Move -> `org` |
| 135 | `i6(a)` | 1 | 38 | 6 | 3 | org/{C}/{I}, org/examInvigilatorDuties/{I}, org/sessionTransitions/{I} | Micro-wrapper | Inline |
| 136 | `a2(a)` | 1 | 42 | 18 | 22 | /orgCodes/{I}, org/inviteCodes/{I} (+20 more) | Shared (DB) | Keep DB |
| 137 | `b6(a)` | 1 | 42 | 14 | 32 | org/members/{I}, org/{C}/{I} (+30 more) | Shared (DB) | Keep DB |
| 138 | `t5(a, b, c)` | 1 | 53 | 2 | 2 | org/{C}/{I}, org/sessionTransitions/{I} | Micro-wrapper | Inline |
| 139 | `p7(a)` | 1 | 101 | 3 | 15 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} (+13 more) | Shared (Org) | Move -> `org` |
| 140 | `e8(a, b, c)` | 1 | 51 | 9 | 10 | org/schools/{S}/markEditLogs/{I}, org/{C}/{I} (+8 more) | Shared (DB) | Keep DB |
| 141 | `p8(a, b, c, d)` | 1 | 65 | 3 | 3 | org/{C}/{I}, org/examInvigilatorDuties/{I}, org/stockTransfers/{I} | Micro-wrapper | Inline |
| 142 | `B(a)` | 1 | 38 | 94 | 61 | org, org/members/{I} (+59 more) | Shared (DB) | Keep DB |
| 143 | `n2(a)` | 1 | 90 | 4 | 2 | /orgCodes/{I}, org | Shared (DB) | Keep DB |
| 144 | `d2(a)` | 1 | 62 | 11 | 60 | /users/{I}, /orgCodes/{I} (+58 more) | Shared (DB) | Keep DB |
| 145 | `c0(a)` | 1 | 61 | 13 | 22 | /users/{I}, org (+20 more) | Shared (DB) | Keep DB |
| 146 | `a3(a, b)` | 1 | 98 | 18 | 20 | org/{C}/{I}, org/teacherLeaves/{I} (+18 more) | Shared (DB) | Keep DB |
| 147 | `k0(a, b, c)` | 1 | 53 | 5 | 4 | org/{C}/{I}, org/teacherLeaves/{I} (+2 more) | Micro-wrapper | Inline |
| 148 | `t6(a)` | 1 | 87 | 2 | 2 | org/{C}/{I}, org/salaryMonthlyRecords/{I} | Micro-wrapper | Inline |
| 149 | `n3(a)` | 1 | 66 | 4 | 4 | org/{C}/{I}, org/feeReceipts/{I} (+2 more) | Shared (DB) | Keep DB |
| 150 | `t7(a)` | 1 | 81 | 2 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 151 | `t8(a)` | 1 | 90 | 2 | 2 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 152 | `i7(a)` | 1 | 71 | 6 | 3 | org/members/{I}, org/joinRequests/{I}, org/inviteCodes/{I} | Shared (Org) | Move -> `org` |
| 153 | `a4(a, b)` | 3 | 84 | 17 | 16 | org/members/{I}, org/inviteCodes/{I} (+14 more) | Shared (DB) | Keep DB |
| 154 | `e1(a, b)` | 1 | 55 | 10 | 4 | org/{C}/{I}, org/schoolCalendars/{I} (+2 more) | Shared (DB) | Keep DB |
| 155 | `g8(a, b, c)` | 1 | 56 | 7 | 15 | org/auditLog/{I}, org/schools/{S}/markEditLogs/{I} (+13 more) | Shared (DB) | Keep DB |
| 156 | `e9(a, b, c, d)` | 1 | 58 | 9 | 10 | org/{C}/{I}, org/feeReceipts/{I} (+8 more) | Shared (DB) | Keep DB |
| 157 | `k1(a)` | 1 | 66 | 5 | 17 | org/{C}/{I}, org/teacherLeaves/{I} (+15 more) | Shared (DB) | Keep DB |
| 158 | `n4(a)` | 1 | 55 | 4 | 3 | org/{C}/{I}, org/cashBookEntries/{I}, org/documentTypes/{I} | Shared (DB) | Keep DB |
| 159 | `t9(a)` | 1 | 55 | 2 | 13 | org/{C}/{I}, org/teacherLeaves/{I} (+11 more) | Shared (DB) | Keep DB |
| 160 | `u0(a)` | 1 | 41 | 2 | 3 | org/{C}/{I}, org/cashBookEntries/{I}, org/documentTypes/{I} | Micro-wrapper | Inline |
| 161 | `n5(a)` | 1 | 41 | 4 | 9 | org/{C}/{I}, org/teacherLeaves/{I} (+7 more) | Shared (DB) | Keep DB |
| 162 | `n6()` | 1 | 92 | 4 | 7 | org/{C}/{I}, org/studentAttendance/{I} (+5 more) | Shared (DB) | Keep DB |
| 163 | `g9(a, b)` | 1 | 46 | 7 | 6 | org/{C}/{I}, org/teacherLeaves/{I} (+4 more) | Shared (DB) | Keep DB |
| 164 | `k2(a, b)` | 1 | 46 | 5 | 5 | org/{C}/{I}, org/salaryRuleConfigs/{I} (+3 more) | Shared (DB) | Keep DB |
| 165 | `h0(a, b)` | 1 | 54 | 7 | 2 | org/{C}/{I}, org/documentTypes/{I} | Shared (Org) | Move -> `org` |
| 166 | `n7(a, b)` | 1 | 55 | 4 | 4 | org/{C}/{I}, org/studentAttendance/{I} (+2 more) | Shared (Org) | Move -> `org` |
| 167 | `p9(a, b)` | 1 | 54 | 3 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 168 | `n8(a, b)` | 1 | 54 | 4 | 2 | org/{C}/{I}, org/examInvigilatorDuties/{I} | Micro-wrapper | Inline |
| 169 | `k3(a, b)` | 1 | 55 | 5 | 3 | org/schools/{S}/coScholastic/{I}, org/{C}/{I}, org/schoolCalendars/{I} | Shared (DB) | Keep DB |
| 170 | `e2(a, b)` | 1 | 46 | 10 | 7 | /users/{I}, org/savedRoles/{I} (+5 more) | Shared (DB) | Keep DB |
| 171 | `n9(a)` | 1 | 89 | 4 | 3 | org/{C}/{I}, org/classDiaryEntries/{I}, org/studentAuthorizedPickups/{I} | Shared (DB) | Keep DB |
| 172 | `k4(a)` | 1 | 80 | 5 | 4 | org/{C}/{I}, org/cashBookEntries/{I} (+2 more) | Shared (DB) | Keep DB |
| 173 | `i8(a)` | 1 | 57 | 6 | 3 | org/auditLog/{I}, org/{C}/{I}, org/cashBookAuditLogs/{I} | Shared (DB) | Keep DB |
| 174 | `b2(a)` | 1 | 63 | 15 | 14 | org/{C}/{I}, org/schoolCalendars/{I} (+12 more) | Shared (Org) | Move -> `org` |
| 175 | `c1(a, b)` | 1 | 73 | 13 | 11 | org/{C}/{I}, org/studentAttendance/{I} (+9 more) | Shared (DB) | Keep DB |
| 176 | `q0()` | 1 | 96 | 3 | 5 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+3 more) | Shared (Org) | Move -> `org` |
| 177 | `u1(a)` | 1 | 100 | 2 | 5 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+3 more) | Shared (Org) | Move -> `org` |
| 178 | `u2(a)` | 1 | 56 | 2 | 4 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+2 more) | Micro-wrapper | Inline |
| 179 | `k5(a)` | 1 | 57 | 3 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Micro-wrapper | Inline |
| 180 | `c2(a)` | 1 | 43 | 13 | 15 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+13 more) | Shared (DB) | Keep DB |
| 181 | `a5(a, b)` | 1 | 44 | 18 | 12 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+10 more) | Shared (Org) | Move -> `org` |
| 182 | `q1()` | 1 | 52 | 3 | 4 | org/{C}/{I}, org/studentAttendance/{I} (+2 more) | Micro-wrapper | Inline |
| 183 | `c3()` | 1 | 56 | 13 | 31 | /users/{I}, /orgCodes/{I} (+29 more) | Shared (DB) | Keep DB |
| 184 | `k6()` | 1 | 56 | 5 | 4 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+2 more) | Micro-wrapper | Inline |
| 185 | `e3()` | 1 | 38 | 10 | 15 | org/schools/{S}/marks/{I}, org/schools/{S}/coScholastic/{I} (+13 more) | Shared (Org) | Move -> `org` |
| 186 | `h1()` | 1 | 68 | 7 | 6 | org/{C}/{I}, org/schoolCalendars/{I} (+4 more) | Shared (Org) | Move -> `org` |
| 187 | `q2(a)` | 12 | 565 | 3 | 3 | org/members/{I}, org/inviteCodes/{I}, org/savedRoles/{I} | Shared (Org) | Move -> `org` |
| 188 | `u3(a)` | 1 | 73 | 2 | 1 | org | Local wrapper | Inline |
| 189 | `d3(a)` | 1 | 78 | 11 | 41 | /orgCodes/{I}, org/members/{I} (+39 more) | Shared (DB) | Keep DB |
| 190 | `f0(a, b, c)` | 1 | 94 | 9 | 12 | org/members/{I}, org/schools/{S}/marks/{I} (+10 more) | Shared (Org) | Move -> `org` |
| 191 | `f8(a, b)` | 1 | 94 | 9 | 62 | org, org/members/{I} (+60 more) | Shared (Org) | Move -> `org` |
| 192 | `u4(a, b)` | 1 | 49 | 2 | 3 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I}, org/studentAttendance/{I} | Micro-wrapper | Inline |
| 193 | `q3(a, b, c)` | 1 | 111 | 3 | 4 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} (+2 more) | Local (subtree) | Move -> `org/schools/{S}` |
| 194 | `h2(a)` | 1 | 53 | 7 | 62 | org, org/members/{I} (+60 more) | Shared (Org) | Move -> `org` |
| 195 | `K(a)` | 1 | 46 | 47 | 62 | org, org/members/{I} (+60 more) | Shared (Org) | Move -> `org` |
| 196 | `e4(a)` | 1 | 59 | 10 | 9 | org, org/auditLog/{I} (+7 more) | Shared (Org) | Move -> `org` |
| 197 | `Q(a)` | 1 | 69 | 35 | 51 | org, org/members/{I} (+49 more) | Shared (Org) | Move -> `org` |
| 198 | `u(a)` | 1 | 53 | 23 | 38 | org/members/{I}, org/auditLog/{I} (+36 more) | Shared (Org) | Move -> `org` |
| 199 | `a1(a, b)` | 1 | 42 | 19 | 32 | org, org/inviteCodes/{I} (+30 more) | Shared (Org) | Move -> `org` |
| 200 | `c4(a, b)` | 1 | 46 | 15 | 15 | org/feePolicy/{S}, org/childSummaries/{I} (+13 more) | Shared (Org) | Move -> `org` |
| 201 | `L(a)` | 1 | 43 | 41 | 57 | org, org/members/{I} (+55 more) | Shared (Org) | Move -> `org` |
| 202 | `q4(a, b)` | 1 | 178 | 4 | 48 | org/schools/{S}, org/schools/{S}/students/{I} (+46 more) | Shared (Org) | Move -> `org` |
| 203 | `a0(a, b)` | 1 | 74 | 22 | 49 | org/members/{I}, org/joinRequests/{I} (+47 more) | Shared (Org) | Move -> `org` |
| 204 | `q(a, b)` | 1 | 63 | 28 | 48 | org, org/members/{I} (+46 more) | Shared (Org) | Move -> `org` |
| 205 | `b0(a, b, c, d)` | 1 | 68 | 16 | 21 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} (+19 more) | Shared (Org) | Move -> `org` |
| 206 | `i9(a, b, c, d)` | 1 | 65 | 5 | 8 | org/schools/{S}/students/{I}, org/{C}/{I} (+6 more) | Shared (Org) | Move -> `org` |
| 207 | `q5(a)` | 4 | 88 | 3 | 3 | org/teachers/{I}, org/libraryBooks/{I}, org/libraryLoans/{I} | Shared (Org) | Move -> `org` |
| 208 | `r(a, b)` | 4 | 89 | 24 | 22 | org/members/{I}, org/joinRequests/{I} (+20 more) | Shared (Org) | Move -> `org` |
| 209 | `a6(a, b)` | 4 | 89 | 14 | 14 | org, org/members/{I} (+12 more) | Shared (Org) | Move -> `org` |
| 210 | `h3(a, b, c)` | 4 | 105 | 8 | 7 | org/teachers/{I}, org/{C}/{I} (+5 more) | Shared (Org) | Move -> `org` |
| 211 | `d4(a, b, c, d)` | 4 | 102 | 11 | 9 | org/schools/{S}/termInfo/{I}, org/teachers/{I} (+7 more) | Shared (Org) | Move -> `org` |
| 212 | `q6(a, b, c, d, e, f)` | 4 | 132 | 3 | 3 | org/schoolCalendars/{I}, org/feeStructures/{I}, org/feeReceipts/{I} | Shared (Org) | Move -> `org` |
| 213 | `u5(a, b, c)` | 4 | 103 | 4 | 3 | org/teacherScopes/{I}, org/busSummaries/{I}, org/driverLinkCodes/{I} | Shared (Org) | Move -> `org` |
| 214 | `y2(a, b, c, d)` | 4 | 102 | 1 | 1 | org/feeStructures/{I} | Local (1 match) | Move -> `org/feeStructures/{I}` |
| 215 | `d5(a, b)` | 1 | 43 | 11 | 17 | org/schools/{S}, org/schools/{S}/termInfo/{I} (+15 more) | Shared (Org) | Move -> `org` |
| 216 | `u6(a, b)` | 4 | 149 | 2 | 2 | org/feeReceipts/{I}, org/cashBookEntries/{I} | Shared (Org) | Move -> `org` |
| 217 | `q7(a, b)` | 3 | 86 | 3 | 3 | org/members/{I}, org/inviteCodes/{I}, org/savedRoles/{I} | Shared (Org) | Move -> `org` |
| 218 | `Z(a, b, c)` | 1 | 77 | 27 | 19 | org/{C}/{I}, org/feeReceipts/{I} (+17 more) | Shared (Org) | Move -> `org` |
| 219 | `f9(a, b, c, d)` | 1 | 92 | 11 | 8 | org/{C}/{I}, org/feePolicy/{S} (+6 more) | Shared (Org) | Move -> `org` |
| 220 | `o0(a, b, c, d, e)` | 1 | 91 | 4 | 3 | org/schools/{S}/students/{I}, org/{C}/{I}, org/parentLinkCodes/{I} | Shared (Org) | Move -> `org` |
| 221 | `q8(a, b, c)` | 1 | 79 | 3 | 3 | org/schools/{S}/markEditLogs/{I}, org/gatePasses/{I}, org/visitorEntries/{I} | Shared (Org) | Move -> `org` |
| 222 | `q9(a, b, c, d)` | 1 | 94 | 3 | 5 | org/schools/{S}/coScholastic/{I}, org/feePolicy/{S} (+3 more) | Shared (Org) | Move -> `org` |
| 223 | `u7(a, b, c, d, e)` | 1 | 91 | 2 | 3 | org/{C}/{I}, org/birthdayWishes/{I}, org/studentAuthorizedPickups/{I} | Shared (Org) | Move -> `org` |
| 224 | `o1(a, b)` | 1 | 69 | 4 | 3 | org/studentInfo/{I}, org/studentDocuments/{I}, org/consentRecords/{I} | Micro-wrapper | Inline |
| 225 | `u8(a, b)` | 1 | 69 | 2 | 3 | org/studentInfo/{I}, org/studentDocuments/{I}, org/consentRecords/{I} | Micro-wrapper | Inline |
| 226 | `r0(a, b)` | 1 | 97 | 3 | 3 | org/studentInfo/{I}, org/studentDocuments/{I}, org/consentRecords/{I} | Shared (Org) | Move -> `org` |
| 227 | `u9(a, b)` | 1 | 69 | 2 | 2 | org/studentInfo/{I}, org/studentDocuments/{I} | Shared (Org) | Move -> `org` |
| 228 | `v0()` | 8 | 384 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 229 | `v1()` | 3 | 179 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 230 | `v2()` | 14 | 821 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 231 | `y3(a, b)` | 6 | 175 | 1 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 232 | `y4(a, b)` | 20 | 1251 | 1 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 233 | `y5(a, b)` | 6 | 268 | 1 | 2 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 234 | `y6(a, b, c)` | 5 | 202 | 1 | 2 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 235 | `y7(a, b, c, d, e, f)` | 11 | 460 | 1 | 2 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 236 | `v3(a)` | 1 | 147 | 2 | 2 | org/schools/{S}/students/{I}, org/schools/{S}/marks/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 237 | `y8(a, b, c)` | 8 | 379 | 1 | 1 | org/schools/{S}/marks/{I} | Local (1 match) | Move -> `org/schools/{S}/marks/{I}` |
| 238 | `y9(a, b)` | 9 | 393 | 1 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 239 | `z0(a, b, c)` | 4 | 176 | 1 | 1 | org/schools/{S}/marks/{I} | Local (1 match) | Move -> `org/schools/{S}/marks/{I}` |
| 240 | `z1(a, b)` | 4 | 141 | 1 | 1 | org/schools/{S}/marks/{I} | Local (1 match) | Move -> `org/schools/{S}/marks/{I}` |
| 241 | `v4(a, b, c)` | 6 | 204 | 2 | 2 | org/schools/{S}/coScholastic/{I}, org/schools/{S}/termInfo/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 242 | `r1(a, b, c)` | 5 | 165 | 3 | 2 | org/schools/{S}/coScholastic/{I}, org/schools/{S}/termInfo/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 243 | `o2(a, b, c, d)` | 1 | 111 | 4 | 4 | org/studentAttendance/{I}, org/studentAttendanceEditLogs/{I} (+2 more) | Shared (Org) | Move -> `org` |
| 244 | `o3(a)` | 1 | 89 | 4 | 5 | org/schools/{S}/students/{I}, org/schools/{S}/termInfo/{I} (+3 more) | Shared (Org) | Move -> `org` |
| 245 | `z2(a, b)` | 6 | 158 | 1 | 1 | org/schoolCalendars/{I} | Local (1 match) | Move -> `org/schoolCalendars/{I}` |
| 246 | `z3(a, b, c, d, e)` | 11 | 465 | 1 | 1 | org/studentAttendance/{I} | Local (1 match) | Move -> `org/studentAttendance/{I}` |
| 247 | `v5(a, b, c)` | 6 | 136 | 2 | 1 | org/schools/{S}/termInfo/{I} | Local (1 match) | Move -> `org/schools/{S}/termInfo/{I}` |
| 248 | `v6()` | 8 | 261 | 2 | 1 | /appConfig/{I} | Local (1 match) | Move -> `/appConfig/{I}` |
| 249 | `z4(a)` | 14 | 992 | 1 | 1 | /appConfig/{I} | Local (1 match) | Move -> `/appConfig/{I}` |
| 250 | `z5(a, b)` | 10 | 491 | 1 | 1 | org/subscription/{I} | Local (1 match) | Move -> `org/subscription/{I}` |
| 251 | `z6(a)` | 4 | 148 | 1 | 1 | org/subscription/{I} | Local (1 match) | Move -> `org/subscription/{I}` |
| 252 | `z7(a, b)` | 18 | 1086 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 253 | `z8(a, b, c)` | 10 | 437 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 254 | `z9(a, b, c, d, e, f)` | 15 | 785 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 255 | `A0(a, b)` | 15 | 664 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 256 | `r2(a)` | 5 | 175 | 3 | 5 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+3 more) | Shared (Org) | Move -> `org` |
| 257 | `v7(a)` | 3 | 86 | 2 | 4 | org/feeReceipts/{I}, org/schoolCertificates/{I} (+2 more) | Shared (Org) | Move -> `org` |
| 258 | `r3(a, b)` | 3 | 87 | 3 | 3 | org/feeReceipts/{I}, org/schoolCertificates/{I}, org/marksheetRegisters/{I} | Shared (Org) | Move -> `org` |
| 259 | `A1(a, b)` | 5 | 162 | 1 | 1 | /users/{I} | Local (1 match) | Move -> `/users/{I}` |
| 260 | `A2(a)` | 4 | 120 | 1 | 1 | /orgCodes/{I} | Local (1 match) | Move -> `/orgCodes/{I}` |
| 261 | `v8(a, b)` | 19 | 1339 | 2 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 262 | `v9(a, b)` | 6 | 340 | 2 | 1 | org/joinRequests/{I} | Local (1 match) | Move -> `org/joinRequests/{I}` |
| 263 | `A3(a)` | 5 | 151 | 1 | 1 | org/savedRoles/{I} | Local (1 match) | Move -> `org/savedRoles/{I}` |
| 264 | `A4(a, b, c)` | 8 | 332 | 1 | 1 | org/inviteCodes/{I} | Local (1 match) | Move -> `org/inviteCodes/{I}` |
| 265 | `A5(a, b)` | 10 | 815 | 1 | 1 | org/schools/{S} | Local (1 match) | Move -> `org/schools/{S}` |
| 266 | `w0(a)` | 8 | 443 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 267 | `w1(a)` | 7 | 353 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 268 | `w2(a)` | 9 | 594 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 269 | `w3(a)` | 15 | 1564 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 270 | `w4(a)` | 6 | 383 | 2 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 271 | `A6(a, b)` | 5 | 185 | 1 | 1 | org/schools/{S}/students/{I} | Local (1 match) | Move -> `org/schools/{S}/students/{I}` |
| 272 | `A7(a, b)` | 7 | 335 | 1 | 1 | org/schools/{S}/marks/{I} | Local (1 match) | Move -> `org/schools/{S}/marks/{I}` |
| 273 | `A8(a, b)` | 8 | 328 | 1 | 1 | org/schools/{S}/markEditLogs/{I} | Local (1 match) | Move -> `org/schools/{S}/markEditLogs/{I}` |
| 274 | `A9(a, b)` | 5 | 149 | 1 | 1 | org/schools/{S}/coScholastic/{I} | Local (1 match) | Move -> `org/schools/{S}/coScholastic/{I}` |
| 275 | `B0(a, b)` | 7 | 315 | 1 | 1 | org/schools/{S}/termInfo/{I} | Local (1 match) | Move -> `org/schools/{S}/termInfo/{I}` |
| 276 | `B1(a)` | 20 | 1317 | 1 | 1 | org/auditLog/{I} | Local (1 match) | Move -> `org/auditLog/{I}` |
| 277 | `B2(a)` | 8 | 359 | 1 | 1 | org/teachers/{I} | Local (1 match) | Move -> `org/teachers/{I}` |
| 278 | `B3(a)` | 10 | 508 | 1 | 1 | org/teacherLeaves/{I} | Local (1 match) | Move -> `org/teacherLeaves/{I}` |
| 279 | `B4(a, b)` | 6 | 277 | 1 | 1 | org/teacherScopes/{I} | Local (1 match) | Move -> `org/teacherScopes/{I}` |
| 280 | `B5(a)` | 8 | 435 | 1 | 1 | org/schoolCalendars/{I} | Local (1 match) | Move -> `org/schoolCalendars/{I}` |
| 281 | `B6(a)` | 6 | 299 | 1 | 1 | org/studentAttendance/{I} | Local (1 match) | Move -> `org/studentAttendance/{I}` |
| 282 | `B7(a)` | 6 | 250 | 1 | 1 | org/studentAttendanceEditLogs/{I} | Local (1 match) | Move -> `org/studentAttendanceEditLogs/{I}` |
| 283 | `B8(a)` | 8 | 387 | 1 | 1 | org/feeStructures/{I} | Local (1 match) | Move -> `org/feeStructures/{I}` |
| 284 | `B9(a, b)` | 8 | 420 | 1 | 1 | org/feePolicy/{S} | Local (1 match) | Move -> `org/feePolicy/{S}` |
| 285 | `r4(a)` | 4 | 170 | 3 | 3 | org/feeReceipts/{I}, org/schoolCertificates/{I}, org/marksheetRegisters/{I} | Shared (Org) | Move -> `org` |
| 286 | `C0(a)` | 12 | 1138 | 1 | 1 | org/feeReceipts/{I} | Local (1 match) | Move -> `org/feeReceipts/{I}` |
| 287 | `C1(a, b)` | 5 | 191 | 1 | 1 | org/feeReceipts/{I} | Local (1 match) | Move -> `org/feeReceipts/{I}` |
| 288 | `C2(a)` | 11 | 656 | 1 | 1 | org/schoolCertificates/{I} | Local (1 match) | Move -> `org/schoolCertificates/{I}` |
| 289 | `C3(a)` | 4 | 94 | 1 | 1 | org/marksheetCounters/{I} | Local (1 match) | Move -> `org/marksheetCounters/{I}` |
| 290 | `C4(a)` | 13 | 729 | 1 | 1 | org/marksheetRegisters/{I} | Local (1 match) | Move -> `org/marksheetRegisters/{I}` |
| 291 | `C5(a, b)` | 13 | 546 | 1 | 1 | org/marksheetRegisters/{I} | Local (1 match) | Move -> `org/marksheetRegisters/{I}` |
| 292 | `C6(a, b)` | 6 | 252 | 1 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 293 | `w5(a, b)` | 5 | 171 | 2 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 294 | `w6(a)` | 5 | 245 | 2 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 295 | `C7(a)` | 8 | 416 | 1 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 296 | `C8(a)` | 7 | 252 | 1 | 1 | org/cashBookAuditLogs/{I} | Local (1 match) | Move -> `org/cashBookAuditLogs/{I}` |
| 297 | `C9(a)` | 7 | 293 | 1 | 1 | org/examInvigilatorDuties/{I} | Local (1 match) | Move -> `org/examInvigilatorDuties/{I}` |
| 298 | `D0(a)` | 24 | 1403 | 1 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 299 | `D1(a)` | 10 | 462 | 1 | 1 | org/stockTransfers/{I} | Local (1 match) | Move -> `org/stockTransfers/{I}` |
| 300 | `D2(a)` | 8 | 292 | 1 | 1 | org/documentTypes/{I} | Local (1 match) | Move -> `org/documentTypes/{I}` |
| 301 | `w7(a)` | 5 | 151 | 2 | 2 | org/studentDocuments/{I}, org/consentRecords/{I} | Shared (Org) | Move -> `org` |
| 302 | `D3(a, b, c)` | 4 | 143 | 1 | 1 | org/salaryMonthlyRecords/{I} | Local (1 match) | Move -> `org/salaryMonthlyRecords/{I}` |
| 303 | `D4(a)` | 8 | 497 | 1 | 1 | org/salaryRuleConfigs/{I} | Local (1 match) | Move -> `org/salaryRuleConfigs/{I}` |
| 304 | `D5(a)` | 8 | 433 | 1 | 1 | org/staffSalaryProfiles/{I} | Local (1 match) | Move -> `org/staffSalaryProfiles/{I}` |
| 305 | `D6(a)` | 15 | 944 | 1 | 1 | org/salaryMonthlyRecords/{I} | Local (1 match) | Move -> `org/salaryMonthlyRecords/{I}` |
| 306 | `D7(a)` | 16 | 976 | 1 | 1 | org/sessionTransitions/{I} | Local (1 match) | Move -> `org/sessionTransitions/{I}` |
| 307 | `w8(a, b)` | 1 | 218 | 2 | 2 | org/{C}/{I}, org/classDiaryEntries/{I} | Shared (Org) | Move -> `org` |
| 308 | `r5(a, b, c, d, e)` | 13 | 567 | 3 | 2 | org/{C}/{I}, org/classDiaryEntries/{I} | Shared (Org) | Move -> `org` |
| 309 | `o4(a, b)` | 3 | 91 | 4 | 2 | org/{C}/{I}, org/birthdayWishes/{I} | Micro-wrapper | Inline |
| 310 | `D8(a)` | 8 | 487 | 1 | 1 | org/classDiaryEntries/{I} | Local (1 match) | Move -> `org/classDiaryEntries/{I}` |
| 311 | `D9(a)` | 8 | 415 | 1 | 1 | org/birthdayWishes/{I} | Local (1 match) | Move -> `org/birthdayWishes/{I}` |
| 312 | `w9(a, b, c, d)` | 4 | 131 | 2 | 2 | org/studentRemarks/{I}, org/parentMeetings/{I} | Shared (Org) | Move -> `org` |
| 313 | `r6(a, b, c, d)` | 4 | 214 | 3 | 2 | org/studentRemarks/{I}, org/parentMeetings/{I} | Shared (Org) | Move -> `org` |
| 314 | `x0(a, b)` | 4 | 116 | 2 | 2 | org/{C}/{I}, org/parentMeetings/{I} | Shared (Org) | Move -> `org` |
| 315 | `E0(a, b, c, d)` | 3 | 94 | 1 | 1 | org/parentMeetings/{I} | Local (1 match) | Move -> `org/parentMeetings/{I}` |
| 316 | `E1(a, b, c, d)` | 3 | 101 | 1 | 1 | org/parentMeetings/{I} | Local (1 match) | Move -> `org/parentMeetings/{I}` |
| 317 | `E2(a)` | 10 | 454 | 1 | 1 | org/studentRemarks/{I} | Local (1 match) | Move -> `org/studentRemarks/{I}` |
| 318 | `E3(a)` | 7 | 240 | 1 | 1 | org/parentMeetings/{I} | Local (1 match) | Move -> `org/parentMeetings/{I}` |
| 319 | `E4(a)` | 8 | 420 | 1 | 1 | org/studentAuthorizedPickups/{I} | Local (1 match) | Move -> `org/studentAuthorizedPickups/{I}` |
| 320 | `E5(a)` | 16 | 957 | 1 | 1 | org/gatePasses/{I} | Local (1 match) | Move -> `org/gatePasses/{I}` |
| 321 | `E6(a)` | 8 | 384 | 1 | 1 | org/visitorEntries/{I} | Local (1 match) | Move -> `org/visitorEntries/{I}` |
| 322 | `E7(a, b)` | 20 | 880 | 1 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 323 | `x1(a)` | 1 | 312 | 2 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 324 | `x2(a)` | 7 | 428 | 2 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 325 | `E8(a, b, c)` | 33 | 1910 | 1 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 326 | `E9(a, b, c)` | 159 | 11373 | 1 | 1 | org/{C}/{I} | Local (1 match) | Move -> `org/{C}/{I}` |
| 327 | `r7(a, b)` | 11 | 338 | 3 | 2 | org/schoolSignatures/{I}, org/schoolSignaturePrintConfigs/{S} | Shared (Org) | Move -> `org` |
| 328 | `F0(a)` | 10 | 526 | 1 | 1 | org/schoolSignatures/{I} | Local (1 match) | Move -> `org/schoolSignatures/{I}` |
| 329 | `F1(a, b)` | 5 | 139 | 1 | 1 | org/schoolSignaturePrintConfigs/{S} | Local (1 match) | Move -> `org/schoolSignaturePrintConfigs/{S}` |
| 330 | `F2(a)` | 7 | 466 | 1 | 1 | org | Local wrapper | Inline |
| 331 | `F3(a)` | 17 | 758 | 1 | 1 | org | Shared (Org) | Move -> `org` |
| 332 | `F4(a, b)` | 18 | 865 | 1 | 1 | org | Shared (Org) | Move -> `org` |
| 333 | `F5(a, b)` | 9 | 390 | 1 | 1 | org/members/{I} | Local (1 match) | Move -> `org/members/{I}` |
| 334 | `F6(a, b)` | 15 | 726 | 1 | 1 | org/joinRequests/{I} | Local (1 match) | Move -> `org/joinRequests/{I}` |
| 335 | `o5(a, b)` | 3 | 81 | 4 | 2 | org/studentAttendance/{I}, org/studentAttendanceEditLogs/{I} | Shared (Org) | Move -> `org` |
| 336 | `F7(a, b)` | 12 | 400 | 1 | 1 | org/childSummaries/{I} | Local (1 match) | Move -> `org/childSummaries/{I}` |
| 337 | `r8(a, b, c)` | 3 | 108 | 3 | 2 | org/schools/{S}/marks/{I}, org/schools/{S}/markEditLogs/{I} | Local (subtree) | Move -> `org/schools/{S}` |
| 338 | `x3(a)` | 5 | 155 | 2 | 1 | org/teacherScopes/{I} | Local (1 match) | Move -> `org/teacherScopes/{I}` |
| 339 | `x4(a, b)` | 5 | 146 | 2 | 1 | org/schoolCertificates/{I} | Local (1 match) | Move -> `org/schoolCertificates/{I}` |
| 340 | `x5(a, b)` | 3 | 105 | 2 | 1 | org/staffSalaryProfiles/{I} | Local (1 match) | Move -> `org/staffSalaryProfiles/{I}` |
| 341 | `H5(a, b)` | 7 | 296 | 1 | 1 | org/cashBookEntries/{I} | Local (1 match) | Move -> `org/cashBookEntries/{I}` |
| 342 | `r9(a)` | 4 | 145 | 3 | 2 | org/childSummaries/{I}, /{P=**}/childSummaries/{I} | Shared (DB) | Keep DB |
| 343 | `x6(a, b)` | 7 | 486 | 2 | 1 | org/childSummaries/{I} | Local (1 match) | Move -> `org/childSummaries/{I}` |
| 344 | `x7(a, b)` | 3 | 91 | 2 | 1 | org/parentLinkCodes/{I} | Local (1 match) | Move -> `org/parentLinkCodes/{I}` |
| 345 | `H6(a)` | 6 | 248 | 1 | 1 | org/childSummaries/{I} | Local (1 match) | Move -> `org/childSummaries/{I}` |
| 346 | `H8(a)` | 8 | 379 | 1 | 1 | org/childSummaries/{I} | Local (1 match) | Move -> `org/childSummaries/{I}` |
| 347 | `x8(a, b, c)` | 24 | 1803 | 2 | 1 | org/childSummaries/{I} | Local (1 match) | Move -> `org/childSummaries/{I}` |
| 348 | `F8(a, b, c, k, m)` | 7 | 366 | 2 | 2 | org/parentLinkCodes/{I}, org/driverLinkCodes/{I} | Shared (Org) | Move -> `org` |
| 349 | `F9(a, col, k, b, c)` | 6 | 223 | 1 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Shared (Org) | Move -> `org` |
| 350 | `H9(a, col, k, uKey)` | 5 | 239 | 2 | 2 | org/parentLinkCodes/{I}, org/driverLinkCodes/{I} | Shared (Org) | Move -> `org` |
| 351 | `G0(a, b, uKey, maxU, col, k)` | 12 | 440 | 2 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Shared (Org) | Move -> `org` |
| 352 | `G1(uKey)` | 8 | 261 | 2 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Shared (Org) | Move -> `org` |
| 353 | `I6()` | 3 | 102 | 2 | 2 | org/parentLinkCodes/{I}, org/driverLinkCodes/{I} | Shared (Org) | Move -> `org` |
| 354 | `I3(a)` | 3 | 80 | 3 | 2 | org/busSummaries/{I}, /{P=**}/busSummaries/{I} | Shared (DB) | Keep DB |
| 355 | `I4(a, b)` | 4 | 153 | 2 | 1 | org/busSummaries/{I} | Local (1 match) | Move -> `org/busSummaries/{I}` |
| 356 | `I5(a, b)` | 4 | 170 | 2 | 1 | org/busSummaries/{I} | Local (1 match) | Move -> `org/busSummaries/{I}` |
| 357 | `I2(a)` | 10 | 563 | 2 | 1 | org/busSummaries/{I} | Local (1 match) | Move -> `org/busSummaries/{I}` |
| 358 | `I0(a, b, c)` | 15 | 864 | 2 | 1 | org/busSummaries/{I} | Local (1 match) | Move -> `org/busSummaries/{I}` |
| 359 | `I7(c, d, k, m)` | 5 | 181 | 2 | 2 | org/childSummaries/{I}, org/busSummaries/{I} | Shared (Org) | Move -> `org` |
| 360 | `I1(a, b)` | 11 | 403 | 1 | 1 | org/busSummaries/{I} | Local (1 match) | Move -> `org/busSummaries/{I}` |
| 361 | `k7(a, b, c)` | 1 | 80 | 5 | 1 | org/studentInfo/{I} | Local (1 match) | Move -> `org/studentInfo/{I}` |
| 362 | `G2(a)` | 1 | 235 | 1 | 1 | org/studentInfo/{I} | Local (1 match) | Move -> `org/studentInfo/{I}` |
| 363 | `G3()` | 13 | 1450 | 1 | 1 | org/studentInfo/{I} | Local (1 match) | Move -> `org/studentInfo/{I}` |
| 364 | `G4(a, b)` | 12 | 760 | 1 | 1 | org/privacyProfile/{S} | Local (1 match) | Move -> `org/privacyProfile/{S}` |
| 365 | `G5(a, b)` | 4 | 113 | 1 | 1 | org/retentionSettings/{S} | Local (1 match) | Move -> `org/retentionSettings/{S}` |
| 366 | `G6(a)` | 10 | 619 | 1 | 1 | org/dataRequests/{I} | Local (1 match) | Move -> `org/dataRequests/{I}` |
| 367 | `G7(a)` | 8 | 440 | 1 | 1 | org/incidentLog/{I} | Local (1 match) | Move -> `org/incidentLog/{I}` |
| 368 | `j0(a, b)` | 4 | 135 | 6 | 3 | org/curriculumPlans/{I}, org/curriculumTemplates/{I}, org/curriculumSettings/{S} | Shared (Org) | Move -> `org` |
| 369 | `x9(a, b, c)` | 1 | 304 | 2 | 1 | org/curriculumPlans/{I} | Local (1 match) | Move -> `org/curriculumPlans/{I}` |
| 370 | `G8(a)` | 5 | 156 | 1 | 1 | org/curriculumPlans/{I} | Local (1 match) | Move -> `org/curriculumPlans/{I}` |
| 371 | `G9(a)` | 4 | 137 | 1 | 1 | org/curriculumTemplates/{I} | Local (1 match) | Move -> `org/curriculumTemplates/{I}` |
| 372 | `H0(a, b)` | 5 | 171 | 1 | 1 | org/curriculumSettings/{S} | Local (1 match) | Move -> `org/curriculumSettings/{S}` |
| 373 | `s0(a, b)` | 6 | 193 | 3 | 2 | org/curriculumPlans/{I}, org/curriculumSettings/{S} | Shared (Org) | Move -> `org` |
| 374 | `k8(a, b)` | 4 | 162 | 5 | 3 | org/libraryBooks/{I}, org/libraryLoans/{I}, org/librarySettings/{S} | Shared (Org) | Move -> `org` |
| 375 | `k9(a, b)` | 4 | 109 | 5 | 3 | org/libraryBooks/{I}, org/libraryLoans/{I}, org/librarySettings/{S} | Shared (Org) | Move -> `org` |
| 376 | `H1(a)` | 5 | 270 | 1 | 1 | org/libraryBooks/{I} | Local (1 match) | Move -> `org/libraryBooks/{I}` |
| 377 | `H2(a)` | 10 | 542 | 1 | 1 | org/libraryLoans/{I} | Local (1 match) | Move -> `org/libraryLoans/{I}` |
| 378 | `H3(a, b)` | 6 | 381 | 1 | 1 | org/librarySettings/{S} | Local (1 match) | Move -> `org/librarySettings/{S}` |
| 379 | `H4(a, b, c)` | 7 | 309 | 1 | 1 | org/libraryLoans/{I} | Local (1 match) | Move -> `org/libraryLoans/{I}` |
