# Firestore Rules Map (`firestore.rules`)

Reference map of helper functions, collection rules, wildcard dispatchers, request read budgets, and authoring guidelines after the **TASK RULES-SLIM** refactor (zero allow/deny behaviour changes).

## 1. Compiled AST Size & Headroom

| Metric | Baseline (orig) | Refactored (`firestore.rules`) | Limit |
|---|---:|---:|---:|
| Source file size | `163,649 B` | `138,605 B` (`-25,044 B`) | — |
| Full compiled AST | `~625 KB` | `588,466 B` | — |
| Stripped compiled AST | `227,974 B` | `197,608 B` (`-30,366 B`) | CI guard `230,000 B` / Firebase `256,000 B` |
| Headroom freed | `2,026 B` under guard | **`32,392 B`** under CI guard / **`58,392 B`** under Firebase hard limit | Guard warns below `15,000 B` |

- `scripts/check-firestore-rules-size.mjs` enforces the `230,000 B` stripped AST ceiling and emits a `WARNING:` whenever headroom drops below `15,000 B`.

---

## 2. Helper Function Reference (293 Functions)

### 2.1 Auth, Request Aliases & Primitive Validators
| Helper | Purpose |
|---|---|
| `isAuth()` | Returns true if `request.auth != null`. |
| `me()` | Returns `request.auth.uid`. |
| `inD()` | Returns `request.resource.data`. |
| `exD()` | Returns `resource.data`. |
| `strM(v, maxL)` | String with `size() <= maxL`. |
| `strR(v, minL, maxL)` | String with `minL <= size() <= maxL`. |
| `int0(v)` | Integer `>= 0`. |
| `int1(v)` | Integer `>= 1`. |
| `intR(v, minV, maxV)` | Integer in `[minV, maxV]`. |
| `listM(v, maxL)` | List with `size() <= maxL`. |
| `listR(v, minL, maxL)` | List with `minL <= size() <= maxL`. |
| `mapM(v, maxL)` | Map with `size() <= maxL`. |
| `sM2(a, b, m)` / `sM3(a, b, c, m)` | Check 2 or 3 strings with max length `m`. |
| `sR2(a, b, lo, hi)` | Check 2 strings within length `[lo, hi]`. |
| `s120(v)`, `s80(v)`, `s60(v)`, `s40(v)` | Required non-empty strings bounded at 120, 80, 60, or 40 chars. |
| `sm24(v)`, `sm40(v)`, `sm120(v)`, `sm128(v)`, `sm160(v)`, `sm300(v)`, `sm260k(v)` | Optional-empty strings (`size() <= N`) for 24..260,000 chars. |
| `b2(a, b)`, `b3(a, b, c)` | Check 2 or 3 booleans. |
| `i02(a, b)`, `i04(a, b, c, d)` | Check 2 or 4 integers `>= 0`. |
| `iR2(a, b, lo, hi)` | Check 2 integers in `[lo, hi]`. |
| `lm2(a, b, m)`, `sl2(a, b, m)` | Check 2 lists (`listM`) or 2 string-lists (`strL`) up to `m`. |
| `pairR(u, n)`, `pairM(u, n)`, `pairRM(u, n)` | Validate UID (`1..128` or `<=128`) + display name (`1..120` or `<=120`) pairs. |

### 2.2 Optional Keys, Keyset Enforcement & Immutability
| Helper | Purpose |
|---|---|
| `oS(d, k, m)` / `oS2(d, a, b, m)` | Optional string field(s) capped at `m` chars. |
| `oI(d, k, a, b)` / `oI2(d, a, b, lo, hi)` | Optional int field(s) within `[a, b]` or `[lo, hi]`. |
| `oB(d, k)` / `oB2(d, a, b)` / `oB3(d, a, b, c)` | Optional bool field(s). |
| `oTs(d, k)` | Optional past/present timestamp (`tsOk`). |
| `oM(d, k, m)` / `oSL(d, k, m)` | Optional map (`mapM`) or string list (`strL`) capped at `m`. |
| `kEx(d, ks)` | Exact keyset match (`d.size() == ks.size() && d.keys().hasAll(ks)`). |
| `kOpt(d, req, opt)` | Required keys `req` present and total keys subset of `req + opt`. |
| `df(ks)` | Update diff (`inD().diff(exD()).affectedKeys().hasOnly(ks)`). |

### 2.3 IDs, Timestamps, Enums & Audit Bundles
| Helper | Purpose |
|---|---|
| `idOk(id)`, `id2(a, b)`, `id3(a, b, c)`, `okId(id)` | Safe doc/entity ID (`^[a-zA-Z0-9_\-]+$`, `1..128`); `okId` also requires `isAuth()`. |
| `vOC(code)` | Valid org join code (`^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$`, len `4..30`). |
| `tsOk(ts)`, `hasTs(d)` | Server timestamp `<= request.time`; `hasTs` checks `createdAt` + `updatedAt`. |
| `isoOk(val)`, `iso2(a, b)` | ISO date `^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$`. |
| `vYM(ym)` | Year-month `^\d{4}-\d{2}$` (len 7). |
| `pMode(v)`, `isDay(v)`, `isComp(v)`, `staffRole(r)` | Allowed enums for payment modes, weekdays, exam components, and non-owner staff roles (`OFFICE_OPERATOR`, `TEACHER`, `OTHER`). |
| `strL(listVal, maxLen)` | Bounded list whose element 0 (when non-empty) is a string. |
| `sfP(u, n)`, `sfPM(u, n, ms)` | Actor UID equals `me()`, required non-empty name, optional non-negative millis. |
| `uUM(d)`, `uSS(d)`, `uSF(d)`, `hasCTs(d)`, `hasFTs(d)` | Standard `updatedByUid`/`updatedByName`/`clientEditedAtMs`/`updatedAt`/`createdAt` validators. |
| `kUpd3()`, `kUpd4()`, `kUpdC5()`, `kUpdMs4()`, `kUpdU()` | Canonical key tuples for editor metadata and timestamp fields. |
| `kCT`, `kFT`, `kUS`, `kUF`, `kUU` | Exact-keyset + editor-metadata combinations (`kEx` + strict/flex/UID-only create or update). |
| `uNM(d)`, `cByS(d)`, `aByS(d)` | `updatedBy*` (with `updatedAtMs`), `createdBy*`, and `actor*` self-identity checks. |
| `sSe(d)`, `csOk(d, maxS)` | Validates `(schoolId, session)` pair and `(className, section)` pair. |
| `kCr3()`, `kCrTs5()`, `kCancel4()`, `kStu6()`, `kIssuedStu()` | Shared key arrays for creator, cancellation, student identity, and issued register docs. |
| `isZeroCancel(d)`, `isZeroCancelFull(d)` | Asserts initial non-cancelled state on create. |
| `msOk(ms)` | Int timestamp bounded at `<= request.time.toMillis() + 300000` (5m clock skew). |
| `sameCr()`, `sameStu()`, `ssC()`, `sssC()` | Update immutability checks for `createdAt`, `studentId`, `schoolId`, and `session`. |
| `vPerm(perms)`, `isValidSettingsMap(s)` | Validates the 8..23 module permission map and organisation `settings` object. |

### 2.4 Path Builders & RBAC Helpers
| Helper | Purpose |
|---|---|
| `pOC`, `pMem`, `pOrg`, `pTS`, `pSch`, `pStu`, `pInv`, `pTch`, `pCBS`, `pSML`, `pCS`, `pPLC` | Document reference builders for orgCodes, members, orgs, teacherScopes, schools, students, inviteCodes, teachers, cashBookSettings, salaryMonthLocks, childSummaries, parentLinkCodes. |
| `mEx(orgId)`, `mDa(orgId)`, `actM(orgId)`, `isOwn(orgId)`, `td(orgId)` | Membership existence, member data lookup, active status, active `OWNER` check, and sole-owner teardown (`!existsAfter(pOrg(orgId))`). |
| `mOw(m)`, `mInSchool(m, schoolId)`, `mAS(m, schoolId)`, `mView(m, k)`, `mEdit(m, k)`, `isActiveTeacher(orgId)` | Pure in-memory member role, school-scope (`schools` / legacy `allowedSchoolIds`), and module-permission checks. |
| `modV`, `modV2`, `modV3`, `modV5`, `modE`, `modE2`, `modE3`, `inSch` | Active-member org-wide view/edit checks and school-scope check. |
| `actOwM(orgId, uid)`, `salOk(orgId, incomingPerms)` | Target-UID active owner verification; salary-privilege escalation guard. |
| `schW`, `schW2`, `schW3`, `schR`, `schR2` | Combined school-scope + module edit/view checks for 1–3 modules. |
| `canUpdateStudent(orgId, schoolId)` | Student update gate: Owner-only `LEFT`/`ARCHIVED` transitions; full edit vs transport-only field-diff split. |
| `isExamOpenForTeacher`, `canEditMarkScope`, `hasAnyTeacherSubjectScope`, `canTeacherReadMarkByScope`, `canEditMarkDoc` | Enforces teacher subject/section scope and `schools.openExamsForTeachers` window on marks. |
| `canReadStudents`, `canGetMark`, `canListMarks` | Multi-module + teacher-scope read gates for students and marks. |
| `isCTSt`, `eCoS`, `isCTS`, `hasCT`, `isCTD` | Class-teacher scope resolution against `teacherScopes.classTeacherSections`. |
| `canEditSchoolCalendar`, `canEditStudentAttendance`, `canRecalculateTermAttendance` | Attendance module & class-teacher days-back edit window enforcement. |
| `isAppOwner()` | Token custom claim `appOwner == true` or verified app-owner email check for `appConfig/adsConfig`. |
| `isValidOrgSubscriptionMap`, `isValidAdsWatchedWindow`, `isValidRemoteAdsConfig`, `isValidOrgPlanCreate`, `isValidOrgPlanCacheUpdate`, `isValidSelfAdFreeUpdate` | Ads, remote config, Play subscription read-only enforcement, N7 school plan trial/free initialization & child-count cache updates, and bounded self ad-free reward updates. |
| `canInviteRedeemCreate`, `canActorUpdateMember`, `canUpdateMemberDoc`, `canWriteOrganisation`, `canUpdateOrganisation`, `canCreateMemberDoc`, `canUpdateJoinRequest` | Org creation/update/ownership-transfer, member onboarding/invite redemption/self-profile edits, and join-request workflows. |
| `canListTeacherScopes`, `canWriteCertType`, `canEditSalaryProfileSch`, `canUpdateChildSummary` | Teacher-scope listing, Owner-only TC gate, multi-school salary profile gate, and 3-way `childSummaries` update router. |
| `isCancelMeta`, `isCancelDiff6`, `isValidIssuedCancel` | Shared cancellation metadata + 6-key diff checks for issued receipts, certificates, and marksheets. |
| `rDiary`, `wDiary`, `rBday`, `rRemC`, `wRemC`, `canReadAnyRemarksInSchool`, `canReadParentMeetingDoc`, `canWriteParentMeetingDoc`, `canReadAuthorizedPickups`, `canWriteAuthorizedPickups`, `canReadGateForSchool`, `canWriteGateForSchool`, `rSig`, `canUpdateCashBookEntry`, `canStaffWriteChildSummary`, `canIssueParentCode`, `canReadChildSummaryAsGuardian`, `validLinkRedeem`, `canGuardianSelfLink`, `canGuardianSelfUnlink` | Feature-specific RBAC & workflow gates for Diary, Birthdays, Student Remarks, PTMs, Pickups, Gate/Visitors, Signatures, Cash Book, and Parent Bridge (`childSummaries` / `parentLinkCodes`). |

### 2.5 Entity Schema Validators & Wildcard Dispatchers
- **Core & Academics**: `isValidUserAccount`, `isValidOrgCodeReservation`, `isValidOrganisation`, `isValidMember`, `isValidJoinRequest`, `isValidSavedRole`, `isValidInviteCode`, `isValidSchool`, `isValidStudent`, `isValidMark`, `isValidMarkEditLog`, `isValidCoScholastic`, `isValidTermInfo`, `isValidAuditEntry`, `isValidTeacher`, `isValidPeriodStructure`, `isValidClassAssignment`, `isValidSubjectRule`, `isValidTimetableCell`, `isValidTeacherLeave`, `isValidSubstitution`, `isValidTimetableUndoSnapshot`, `isValidTeacherScope`, `isValidTeacherAttendance`, `isValidSchoolCalendar`, `isValidStudentAttendance`, `isValidStudentAttendanceEditLog`.
- **Fees, Cash Book, Certificates, Marksheets, Enquiry, Exams, Stock, Transport, Salary, Session**: `isValidFeeStructure`, `isValidFeePolicy`, `isValidStudentFeeOverride`, `isIssuedDocCore`, `isValidFeeReceiptCreate`, `canIssueReceiptWithConcession`, `isValidFeeMessageSentLog`, `isValidSchoolNotice`, `isValidFeeAuditLog`, `isValidSchoolCertificateCreate`, `isValidMarksheetCounter`, `isValidMarksheetRegisterCreate`, `isValidMarksheetRegisterUpdate`, `cashBookApprovalLimit`, `canRecordCashBookExpense`, `isValidCashBookSettings`, `isCashBookBodyCore`, `isValidCashBookEntryCreate`, `isValidCashBookDayClosing`, `isValidCashBookAuditLog`, `isValidEnquirySettings`, `isValidAdmissionEnquiry`, `isValidExamSchedule`, `isValidExamRoom`, `isValidExamSeating`, `isValidExamInvigilatorDuty`, `isValidStockTransaction`, `isValidTransportRoute`, `isValidTransportVehicleDocument`, `isValidTransportSettings`, `isSalaryMonthLockedInRules`, `isValidSalaryRuleConfig`, `isValidStaffSalaryProfile`, `isValidSalaryMonthlyRecord`, `isValidStaffSalaryAdvance`, `isValidSalaryMonthLock`, `isValidSalaryAuditLog`, `isValidSchoolClassOrder`, `isValidSessionTransition`, `isValidPromotionRecord`, `isValidBulkImportLog`, `isValidBackupExportLog`.
- **Diary, Birthdays, Remarks, PTM, Gate, Signatures, Parent Bridge**: `isValidClassDiaryEntry`, `isValidClassDiaryHistory`, `isValidSchoolBirthdayConfig`, `isValidBirthdayWish`, `isValidStudentRemarkCreate`, `isValidSchoolRemarkCategoryConfig`, `isValidParentMeeting`, `isValidAuthorizedPickup`, `isValidGatePass`, `isValidVisitorEntry`, `isValidSchoolSignatureCreate`, `isValidSignaturePrintConfig`, `isValidChildSummary`, `isValidParentLinkCode`.
- **4 Wildcard Dispatcher Families**:
  - `isSchoolCfgCol(col)`, `canReadSchoolCfg`, `canWriteSchoolCfg`
  - `isStdCrudCol(col)`, `isValidStdCrudDoc`, `stdCrudMod`, `canReadStdCrud`
  - `isFeeOpsCol(col)`, `canReadFeeOps`, `feeOpsMod`, `isValidFeeOps`, `canWriteFeeOps`
  - `isAppendLogCol(col)`, `canReadAppendLog`, `canCreateAppendLog`

---

## 3. Collection / Subcollection -> Rule Mapping

### 3.1 Top-Level & Collection-Group Paths
| Match Path | Read (`get` / `list`) | Write (`create` / `update` / `delete`) |
|---|---|---|
| `/{document=**}` | `false` (default deny) | `false` (default deny) |
| `/users/{uid}` | `get`: self (`me() == uid`); `list`: `false` | `create/update`: self + `isValidUserAccount`; `delete`: self |
| `/orgCodes/{code}` | `get`: signed-in + `vOC(code)`; `list`: `false` | `create`: owner matches + `getAfter(org).ownerUid == me()`; `update`: owner-only `name`/`ownerUid` + `org` transfer consistency; `delete`: `exD().ownerUid == me()` |
| `/organisations/{orgId}` | `get`: `actM(orgId)`; `list`: `false` | `canWriteOrganisation` (`create` atomic w/ `orgCode` + `OWNER` member; `update`: settings/session/ownership transfer, `subscription` immutable); `delete`: `isOwn(orgId)` |
| `/{path=**}/childSummaries/{childKey}` | `get`: `canReadChildSummaryAsGuardian`; `list`: `me() in resource.data.guardianUids` (status/expiry enforced on doc eval) | Read-only collection group |
| `/appConfig/{configId}` | `get`: `isAuth() && configId == 'adsConfig'`; `list`: `false` | `isAppOwner() && configId == 'adsConfig'` |
| `/{col}/{docId}` (`subscriptionPurchaseLocks`, `rewardedAdNonces`, `rewardedAdTransactions`) | `false` | `false` (server-only via Admin SDK) |

### 3.2 School-Nested Subcollections (`/organisations/{orgId}/schools/{schoolId}/...`)
| Subcollection | Read | Write / Delete |
|---|---|---|
| `schools/{schoolId}` | `get`: `inSch`; `list`: active Owner or `allSchools == true` | `create`: bootstrap owner or `modE('settings')`; `update`: Owner (`classGroups`/`classes`/`renameAliases`), Settings editor, or Teachers (`classTeacherNamesBySection`); `delete`: Owner |
| `.../students/{studentId}` | `canReadStudents` | `create`: `students`/`studentRegister`/`enquiry`/`sessionPromotion` school edit; `update`: `canUpdateStudent` + `isValidStudent`; `delete`: `students`/`studentRegister`/`sessionPromotion` |
| `.../marks/{markId}` | `get`: `canGetMark`; `list`: `canListMarks` | `create/update`: `isValidMark` + `canEditMarkDoc`; `delete`: `canEditMarkDoc(exD())` |
| `.../markEditLogs/{logId}` | `schR(orgId, 'marks', schoolId)` | `create`: `isValidMarkEditLog` + `canEditMarkDoc`; `update`: `false`; `delete`: teardown `td(orgId)` |
| `.../coScholastic/{coId}` | `schR2('coScholastic', 'reports')` | `create/update/delete`: `eCoS(orgId, schoolId, studentId)` (`classTeacher` scope enforced for teachers) |
| `.../termInfo/{termInfoId}` | `inSch` + (`coScholastic`/`reports`/`attendance` view or `hasCT`) | `create/update`: `eCoS` or `canRecalculateTermAttendance` (attendance-fields only); `delete`: `eCoS` |

### 3.3 Explicit `/organisations/{orgId}/...` Subcollections
| Subcollection | Read | Write / Delete |
|---|---|---|
| `members/{memberUid}` | `get`: self or `members` view; `list`: `members` view | `create`: `canCreateMemberDoc` (Owner bootstrap, `members` edit, or invite redeem); `update`: `canUpdateMemberDoc` (self ad-free `<=24h`, self profile, member admin edit w/ salary guard, Owner transfer); `delete`: Owner teardown or non-Owner by self/Owner |
| `joinRequests/{reqUid}` | `get`: self or `members` view; `list`: `members` view | `create`: self pending request; `update`: `canUpdateJoinRequest`; `delete`: self or `members` edit |
| `inviteCodes/{inviteCode}` | `get`: signed-in valid ID; `list`: `members` view | `create`: Owner; `update`: one-time self-redeem atomic w/ `members/{me()}`; `delete`: Owner |
| `savedRoles/{roleId}` | `modV('members')` | `create/update`: Owner + `salOk`; `delete`: Owner or `td(orgId)` |
| `auditLog/{entryId}` | `isOwn(orgId)` | `create`: `actM` or atomic org create; `update`: `false`; `delete`: `td(orgId)` |
| `deletedUsers/{deletedUid}` | `actM(orgId)` | `create`: self active member; `update`: `false`; `delete`: `td(orgId)` |
| `teachers/{teacherId}` | `teachers`/`exams`/`resultAnalysis`/`classDiary`/`salary`/`timetable` or self linked `timetable`/`marks` | `create/update`: `teachers` edit or active teacher self-profile (`tchr_member_{me()}`); `delete`: `teachers` edit |
| `teacherLeaves/{leaveId}` | `modV3('timetable', 'exams', 'salary')` | `create/update`: `timetable` edit or self-teacher `PENDING`/`CANCELLED`; `delete`: `timetable` edit |
| `teacherScopes/{memberUid}` | `get`: self `actM` or `canListTeacherScopes`; `list`: `canListTeacherScopes` | `create/update`: `modE2('teachers', 'members')`; `delete`: `modE2('teachers', 'members')` or self cleanup when removed |
| `schoolCalendars/{calId}` | `attendance`/`reports`/`coScholastic`/`settings`/`sessionPromotion` or `hasCT` | `create/update`: `canEditSchoolCalendar`; `delete`: Owner |
| `studentAttendance/{attId}` | `attendance`/`reports`/`coScholastic` school-scoped or `isCTD` | `create/update`: `canEditStudentAttendance` (date-window limit for teachers); `delete`: Owner |
| `studentAttendanceEditLogs/{logId}` | `attendance` school-scoped or `isCTD` | `create`: Owner or `attendance` edit or `isCTD`; `update`: `false`; `delete`: `td(orgId)` |
| `feeStructures/{structureId}` | `modV5('fees', 'stock', 'exams', 'transport', 'sessionPromotion')` | `create/update`: `fees`/`stock`/`sessionPromotion` (`stock` update restricted to `optionalCatalogue`); `delete`: Owner |
| `feePolicy/{schoolId}` | `get`: `schR2('fees', 'settings', schoolId)`; `list`: `inSch` + `modV2('fees', 'settings')` | `create/update`: `schW2('fees', 'settings', schoolId)` + `isValidFeePolicy`; `delete`: `td(orgId)` or Owner |
| `feeReceipts/{receiptId}` | `modV5('fees', 'cashBook', 'stock', 'exams', 'transport') \|\| modV('sessionPromotion')` | `create`: `fees` edit + `canIssueReceiptWithConcession` (`>20%` requires Owner approval), optional `policySnapshot`; `update`: cancel-only (`ISSUED -> CANCELLED`); `delete`: `td(orgId)` |
| `schoolCertificates/{certId}` | `modV('certificates')` | `create`: `canWriteCertType` (`TC` Owner-only); `update`: `isValidIssuedCancel` + `canWriteCertType`; `delete`: `td(orgId)` |
| `cashBookEntries/{entryId}` | `cashBook` view or `transport` view on `sourceModule == 'TRANSPORT'` | `create`: `cashBook` or `transport` expense + `canRecordCashBookExpense`; `update`: `canUpdateCashBookEntry`; `delete`: `td(orgId)` |
| `cashBookAuditLogs/{logId}` | `cashBook` view or `transport` view on `TRANSPORT` | `create`: `cashBook` or `transport` edit on `TRANSPORT`; `update`: `false`; `delete`: `td(orgId)` |
| `examInvigilatorDuties/{dutyId}` | `exams` view or active member own `teacherUid == me()` | `create/update/delete`: `schW('exams')` |
| `salaryRuleConfigs/{configId}` | `modV('salary')` | `create/update`: `schW('salary')` (toggle `allowTeachersToViewOwnSlips` is Owner-only); `delete`: Owner |
| `staffSalaryProfiles/{profileId}` | `modV('salary')` | `create/update`: `canEditSalaryProfileSch`; `delete`: Owner or `canEditSalaryProfileSch` |
| `salaryMonthlyRecords/{recordId}` | `modV('salary')` or own record when `teacherSelfViewEnabled == true` | `create/update`: `schW('salary')` + month lock guard (Owner override/self-view toggle); `delete`: Owner |
| `sessionTransitions/{transitionId}` | `modV('sessionPromotion')` | `create/update`: `schW('sessionPromotion')` (`UNDONE` Owner-only); `delete`: Owner |
| `classDiaryEntries/{entryId}` | `rDiary` (school-scoped) | `create/update/delete`: `wDiary` (author-only edit/delete + Owner override) |
| `birthdayWishes/{wishId}` | `rBday` (school-scoped) | `create/update/delete`: `rBday` |
| `studentRemarks/{remarkId}` | `rRemC` (class teacher or `studentRemarks` view) | `create`: `wRemC`; `update`: `wRemC` follow-up completion or cancel-with-reason; `delete`: `td(orgId)` |
| `parentMeetings/{meetingId}` | `canReadParentMeetingDoc` | `create/update`: `canWriteParentMeetingDoc`; `delete`: Owner + `inSch` |
| `studentAuthorizedPickups/{pickupId}` | `canReadAuthorizedPickups` | `create/update/delete`: `canWriteAuthorizedPickups` |
| `gatePasses/{passId}` | `canReadGateForSchool` | `create`: `canWriteGateForSchool`; `update`: Owner cancel-only (`ACTIVE -> CANCELLED`); `delete`: `td(orgId)` |
| `visitorEntries/{visitorId}` | `canReadGateForSchool` | `create/update`: `canWriteGateForSchool` (`IN -> OUT`); `delete`: `td(orgId)` |
| `schoolSignatures/{sigId}` | `rSig` | `create`: Owner; `update`: Owner deactivate (`active: true -> false`); `delete`: `td(orgId)` |
| `schoolSignaturePrintConfigs/{schoolId}` | `rSig` | `create/update`: Owner; `delete`: `td(orgId)` |
| `marksheetCounters/{counterId}` | `isOwn(orgId)` | `create/update`: Owner monotonic increment; `delete`: `td(orgId)` |
| `marksheetRegisters/{recordId}` | `isOwn(orgId)` | `create`: Owner; `update`: Owner cancel / re-issue link / reprint increment; `delete`: `td(orgId)` |
| `subscription/{docId}` | `get`: `docId == 'current' && isOwn(orgId)`; `list`: `false` | `create`: N7 `aarambh` `TRIAL_7D`/`FREE` <= 8d; `update`: activeChildCount cache only; `delete`: `td(orgId)` |
| `childSummaries/{childKey}` | `get`: `actM` if missing else guardian or `inSch`; `list`: guardian or `inSch` | `create`: `canStaffWriteChildSummary` + `isValidChildSummary`; `update`: `canUpdateChildSummary`; `delete`: `td(orgId)` |
| `parentLinkCodes/{code}` | `get`: `okId(code)`; `list`: `modV3('students', 'studentRegister', 'settings')` | `create`: `canIssueParentCode`; `update`: staff revoke OR atomic self-link decrement matching `getAfter(pCS(...))`; `delete`: `td(orgId)` or Owner |
| `studentInfo/{studentId}` | `get`: `idOk(studentId)` + `actM` + `inSch` + (`students`/`studentRegister` view or Owner); `list`: `actM` + `inSch(exD().schoolId)` + (`students`/`studentRegister` view or Owner) | `create/update`: `idOk(studentId)` + `schW2('students', 'studentRegister')` + `isValidStudentInfoDoc(studentId)` (strict 4-digit `aadhaarLast4`, no full Aadhaar, no `studentId`/`schoolId` mutation); `delete`: `td(orgId)` or `schW2('students', 'studentRegister')` |
| `stockTransfers/{transferId}` | `modV('stock')` + `inSch(fromSchoolId)` or `inSch(toSchoolId)` | `create/update`: Owner-only (`isOwn(orgId)`), `PENDING -> ACCEPTED \| CANCELLED` state machine, immutable `fromSchoolId`/`toSchoolId`/`itemId`/`qty`; `delete`: `td(orgId)` |
| `studentDocuments/{studentId}` | `get`: `idOk(studentId)` + `actM` + `inSch` + `modV2('students', 'studentRegister')`; `list`: `actM` + `inSch(exD().schoolId)` + `modV2('students', 'studentRegister')` | `create/update`: `idOk(studentId)` + `schW2('students', 'studentRegister')` + `isValidStudentDocumentsDoc(studentId)` (`entries` map `<= 60`, `noteShort <= 80`, no file/image blobs); `delete`: `td(orgId)` or `schW2('students', 'studentRegister')` |

### 3.4 The 4 Wildcard Dispatchers under `/organisations/{orgId}/{col}/{docId}`
1. **School-ID-keyed Configs (`isSchoolCfgCol`)**: `periodStructures` (`teachers`), `timetableLayouts` (`teachers`/`timetable`), `schoolClassOrders` (`sessionPromotion`), `schoolBirthdayConfigs` (`students`/`studentRegister`/`teachers`/`settings`), `studentRemarkCategories` (`isOwn` + `inSch`; delete `td(orgId)`), `stockSettings` (`stock`/`settings` view; write `stock` edit, toggling `allowNegativeStock` requires `settings` edit; delete `td(orgId)`).
2. **Standard Module CRUD (`isStdCrudCol`)**: `classAssignments` (`teachers`), `subjectRules` (`teachers`), `timetableCells` (`timetable`), `substitutions` (`timetable`), `timetableUndoSnapshots` (`timetable`), `teacherAttendance` (`timetable`), `schoolNotices` (`fees`), `examSchedules` (`exams`), `examRooms` (`exams`), `examSeatings` (`exams`), `transportRoutes` (`transport`), `transportVehicleDocuments` (`transport`), `stockCategories` (`stock`), `stockItems` (`stock`, `fees` read), `stockSuppliers` (`stock`), `documentTypes` (`students`/`studentRegister`). (Reads include documented cross-module views in `canReadStdCrud`).
3. **Fee / Enquiry / Salary-Ops (`isFeeOpsCol`)**: `studentFeeOverrides` (`fees`/`sessionPromotion`/`stock`, supports optional `stockDueCharges` list `<= 40`), `feeMessageSentLogs` (`fees`), `admissionEnquiries` (`enquiry`), `enquirySettings` (`enquiry`), `staffSalaryAdvances` (`salary`), `salaryMonthLocks` (`isOwn` + `inSch`), `promotionRecords` (`sessionPromotion`), `transportSettings` (`transport`), `cashBookSettings` (`cashBook` w/ Owner approval-limit guard), `cashBookDayClosings` (`cashBook`). (`transportSettings`, `cashBookSettings`, `cashBookDayClosings`, `enquirySettings` delete only on `td(orgId)`).
4. **Append-Only Logs (`isAppendLogCol`, `allow update: if false`)**: `feeAuditLogs` (`fees`), `stockTransactions` (`stock` edit, 10 `txType`s including `ISSUE_*`/`RETURN`/`DAMAGE_LOST`/`STOCK_TAKE_ADJUST`/`TRANSFER_OUT`/`TRANSFER_IN` with `TRANSFER_*` Owner-only), `salaryAuditLogs` (`salary`), `bulkImportLogs` (Owner), `backupExportLogs` (Owner), `classDiaryHistory` (`wDiary`/`rDiary`). (`feeAuditLogs` and `stockTransactions` delete only on `td(orgId)`; others allow Owner delete).

---

## 4. `get()` / `exists()` / `getAfter()` / `existsAfter()` Request Budget Audit

Firestore enforces a hard limit of **10 document access calls per single-document request** (20 for multi-document batches/transactions), and caches identical `(path, pre/after)` lookups within a request.

| Highest-Cost Path | Distinct Paths / Lookups Evaluated | Worst-Case Distinct Budget |
|---|---:|---|
| `/organisations/{orgId}` ownership transfer (`update`) | `members/{me()}` (pre + after), `members/{newOwner}` (pre + after), `orgCodes/{code}` (after) | **5** (`<= 10`) |
| `.../marks/{markId}` (`create` / `update` as teacher) | `members/{me()}`, `schools/{schoolId}`, `teacherScopes/{me()}`, `students/{studentId}` | **4** (`<= 10`) |
| `.../coScholastic`, `.../termInfo` (`write`), `cashBookEntries` (w/ admin approval), `studentAttendance` (as teacher) | `members/{me()}`, `teacherScopes/{me()}` or `cashBookSettings`, plus `students/{studentId}` or `schools/{schoolId}` or `members/{approver}` | **3** (`<= 10`) |
| `organisations` (`create`), `members` (`create` invite redeem), `feeReceipts` (>20% concession), `teacherLeaves` (`PENDING`), `salaryMonthlyRecords`, `childSummaries` (staff), `parentLinkCodes` (redeem) | `members/{me()}` (or none for parent redeem) + 1–2 cross-doc checks (`inviteCodes`/`childSummaries`/`orgCodes`/`salaryMonthLocks`) | **1–3** (`<= 10`) |

All request paths remain strictly `<= 5` distinct document lookups (`<= 50%` of the single-request limit).

---

## 5. Rules of Thumb for Future Chapters

1. **Extend existing wildcard dispatchers before adding new `match` blocks**: New school-scoped CRUD collections fit directly into `isStdCrudCol`, `isSchoolCfgCol`, `isFeeOpsCol`, or `isAppendLogCol` with minimal AST cost.
2. **Compose existing compact helpers**: Use `kOpt`/`kEx`/`kCT`/`kFT`/`kUU`, `sSe`, `csOk`, `schW`/`modV`/`modE`, and `sm*`/`oS*` helpers instead of duplicating raw `keys().hasAll`/`hasOnly` arrays or timestamp boilerplate.
3. **Never introduce single-caller wrapper functions**: Keep 1-off logic inline; only extract a `function` when shared across 2+ rules/validators.
4. **Watch the 1,000 runtime-expression ceiling on wide entities**: Avoid deep helper nesting or multiple runtime `.concat()` calls on `students`-sized validators (>35 fields) where both pre-condition RBAC and full payload schema run in one request. `canUpdateStudent` and `isValidStudent` share direct inline key checks and cached member reads so full-entity student updates remain well below 1,000 expressions.
5. **Run both guards before every push**: Run `node scripts/check-firestore-rules-size.mjs` (verify `strippedAst <= 230,000 B` and no `< 15 KB` warning) and `FIRESTORE_EMULATOR_HOST=... node --test firestore.differential.test.js`.
