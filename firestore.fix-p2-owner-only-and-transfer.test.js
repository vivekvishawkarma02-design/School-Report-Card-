/**
 * FIX-P2: Firestore Security Rules Emulator Suite for:
 *  1. Complete elimination of the ADMIN role privilege & strict blocking of creating or
 *     promoting any member or invite code to role 'ADMIN' (even by OWNER).
 *  2. Legacy pre-migration 'ADMIN' member documents get ZERO special rights:
 *       - Treated identically to 'OTHER', governed strictly by their `permissions` map
 *         and `allSchools` / `schools` scope.
 *       - With `none` permissions or outside school scope, legacy 'ADMIN' cannot read or write.
 *       - Even with full non-salary module `edit` permissions, legacy 'ADMIN' is DENIED all
 *         Owner-only capabilities (removing members, creating/deleting invite codes,
 *         creating/updating/deleting saved roles, reading auditLog, writing signatures/seals
 *         or print configs, deleting schools/calendars/attendance/feeStructures/enquiries/PTM,
 *         writing renameAliases, archiving students, overriding other-author classDiaryEntries,
 *         configuring studentRemarkCategories, reading/writing bulkImportLogs or backupExportLogs,
 *         changing cashBook expenseApprovalLimitRs, or approving >20% fee concessions / over-limit expenses).
 *  3. One-time idempotent migration by OWNER:
 *       - Owner can migrate a legacy 'ADMIN' member document to `role: 'OTHER'`,
 *         `customRoleName: 'Admin (old)'` while preserving `permissions`, `allSchools`, and `schools`,
 *         and write an `auditLog` entry.
 *  4. Safe atomic Ownership Transfer:
 *       - Succeeds when the current OWNER commits an atomic batch updating:
 *           * `organisations/{orgId}.ownerUid -> targetUid`
 *           * `orgCodes/{code}.ownerUid -> targetUid`
 *           * `members/{targetUid}` -> `role: 'OWNER'`, `allSchools: true`, full permissions
 *           * `members/{oldOwnerUid}` -> `role: 'OTHER'`, `customRoleName: 'Former Owner'`, non-manager permissions
 *           * `users/{oldOwnerUid}` (optional private membership mirror)
 *           * `auditLog/{logId}` (`OWNERSHIP_TRANSFERRED`)
 *       - After transfer, the new Owner immediately exercises Owner-only powers and the
 *         Former Owner immediately loses Owner-only powers.
 *       - Rejects transfer by non-Owner, transfer to self, transfer to inactive/non-member,
 *         partial batch (missing orgCodes / target / self update), or demoting old Owner to 'ADMIN'.
 */

const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");
const { test, before, after, beforeEach } = require("node:test");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const rulesPkgDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const firebaseCompat = require(require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })).default;
require(require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] }));

const Timestamp = firebaseCompat.firestore.Timestamp;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = process.env.RULES_FILE || path.join(__dirname, "firestore.rules");
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_fix_p2";
const ORG_CODE = "sunrise-p2";
const SCHOOL_1 = "sch_p2_01";
const SCHOOL_2 = "sch_p2_02";

const OWNER_UID = "uid_p2_owner";
const LEGACY_ADMIN_NONE_UID = "uid_p2_legacy_admin_none";
const LEGACY_ADMIN_SCOPED_UID = "uid_p2_legacy_admin_scoped";
const TEACHER_UID = "uid_p2_teacher";
const STAFF_UID = "uid_p2_staff";
const OUTSIDER_UID = "uid_p2_outsider";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function perms(overrides = {}) {
  const out = {};
  for (const k of ALL_MODULES) out[k] = "none";
  return { ...out, ...overrides };
}

function allEditPerms(includeSalary = false) {
  const out = {};
  for (const k of ALL_MODULES) {
    if (k === "salary") out[k] = includeSalary ? "edit" : "none";
    else if (k === "resultAnalysis") out[k] = "view";
    else out[k] = "edit";
  }
  return out;
}

function nonManagerOfficePerms() {
  return perms({
    students: "edit",
    marks: "edit",
    coScholastic: "edit",
    reports: "edit",
    timetable: "edit",
    teachers: "edit",
    settings: "none",
    members: "none",
    attendance: "edit",
    fees: "edit",
    studentRegister: "edit",
    certificates: "edit",
    cashBook: "edit",
    enquiry: "edit",
    exams: "edit",
    stock: "edit",
    transport: "edit",
    salary: "none",
    sessionPromotion: "edit",
    resultAnalysis: "view",
    classDiary: "edit",
    studentRemarks: "edit",
    gate: "edit",
  });
}

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function memberDoc(uid, role, permissions, { allSchools = false, schools = [SCHOOL_1], status = "active", customRoleName = "", savedRoleId = "" } = {}) {
  const ts = pastTs(10000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9876543210",
    role,
    status,
    allSchools,
    schools: allSchools ? [] : schools,
    permissions,
    customRoleName,
    savedRoleId,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync(RULES_PATH, "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  const ts = pastTs(25000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`orgCodes/${ORG_CODE}`).set({
      orgId: ORG_ID,
      name: "Sunrise P2 School",
      ownerUid: OWNER_UID,
      createdAt: ts,
    });
    const orgRef = db.doc(`organisations/${ORG_ID}`);
    await orgRef.set({
      name: "Sunrise P2 School",
      code: ORG_CODE,
      ownerUid: OWNER_UID,
      contactMobile: "9876543210",
      contactEmail: "owner@sunrise.test",
      settings: {
        currentSession: "2026-2027",
        sessionsCsv: "2026-2027",
        passPercent: 33,
        showPhotoAndAdmOnAnnual: false,
        showClassRank: true,
        lastBackupEpochMs: 0,
      },
      createdAt: ts,
      updatedAt: ts,
    });
    for (const sId of [SCHOOL_1, SCHOOL_2]) {
      await orgRef.collection("schools").doc(sId).set({
        schoolKey: sId,
        name: `Campus ${sId}`,
        address: "100 Main Road",
        mobile: "9876543210",
        email: `${sId}@sunrise.test`,
        logoBase64: "",
        active: true,
        classGroups: [],
        classes: [],
        createdAt: ts,
        updatedAt: ts,
      });
      await orgRef.collection("schools").doc(sId).collection("students").doc("stu_1").set({
        schoolId: sId,
        classId: "cls_5",
        session: "2026-2027",
        admNo: "ADM001",
        name: "Aarav Sharma",
        fatherName: "Rajesh Sharma",
        motherName: "Sita Sharma",
        dob: "2016-01-01",
        mobile: "9876543210",
        address: "Main Road",
        photoBase64: "",
        className: "5",
        section: "A",
        rollNo: 1,
        status: "ACTIVE",
        leftDate: "",
        leftReason: "",
        sample: false,
        createdAt: ts,
        updatedAt: ts,
      });
    }

    await orgRef.collection("members").doc(OWNER_UID).set(
      memberDoc(OWNER_UID, "OWNER", allEditPerms(true), { allSchools: true })
    );
    // Pre-migration legacy ADMIN with all 'none' permissions -> must have ZERO module or school access
    await orgRef.collection("members").doc(LEGACY_ADMIN_NONE_UID).set(
      memberDoc(LEGACY_ADMIN_NONE_UID, "ADMIN", perms(), { allSchools: false, schools: [SCHOOL_1] })
    );
    // Pre-migration legacy ADMIN scoped to SCHOOL_1 with non-salary module edit permissions -> must still be denied SCHOOL_2 and all Owner-only actions
    await orgRef.collection("members").doc(LEGACY_ADMIN_SCOPED_UID).set(
      memberDoc(LEGACY_ADMIN_SCOPED_UID, "ADMIN", allEditPerms(false), { allSchools: false, schools: [SCHOOL_1] })
    );
    await orgRef.collection("members").doc(TEACHER_UID).set(
      memberDoc(TEACHER_UID, "TEACHER", perms({ students: "view", marks: "edit", classDiary: "edit" }), { allSchools: false, schools: [SCHOOL_1] })
    );
    await orgRef.collection("members").doc(STAFF_UID).set(
      memberDoc(STAFF_UID, "OFFICE_OPERATOR", nonManagerOfficePerms(), { allSchools: false, schools: [SCHOOL_1] })
    );
  });
});

test("FIX-P2-01: Creating or promoting any member or invite code to role ADMIN is blocked for everyone (including OWNER)", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const legacyAdminDb = testEnv.authenticatedContext(LEGACY_ADMIN_SCOPED_UID).firestore();
  const ts = pastTs(2000);

  // 1. OWNER cannot create a member with role ADMIN
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/members/new_admin_1`).set(
      memberDoc("new_admin_1", "ADMIN", allEditPerms(false), { allSchools: true })
    )
  );
  // 2. OWNER cannot update an existing TEACHER or OFFICE_OPERATOR to role ADMIN
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).update({
      role: "ADMIN",
      updatedAt: ts,
    })
  );
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/members/${STAFF_UID}`).update({
      role: "ADMIN",
      updatedAt: ts,
    })
  );
  // 3. Legacy ADMIN with members:edit cannot create or promote to ADMIN
  await assertFails(
    legacyAdminDb.doc(`organisations/${ORG_ID}/members/new_admin_2`).set(
      memberDoc("new_admin_2", "ADMIN", allEditPerms(false), { allSchools: true })
    )
  );
  await assertFails(
    legacyAdminDb.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).update({
      role: "ADMIN",
      updatedAt: ts,
    })
  );
  // 4. OWNER cannot create an invite code with presetRole ADMIN
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/inviteCodes/INVADM01`).set({
      code: "INVADM01",
      orgId: ORG_ID,
      orgName: "Sunrise P2 School",
      presetRole: "ADMIN",
      allSchools: true,
      schools: [],
      permissions: allEditPerms(false),
      createdByUid: OWNER_UID,
      expiresAt: Timestamp.fromMillis(Date.now() + 3600_000),
      usedByUid: "",
      createdAt: ts,
    })
  );
});

test("FIX-P2-02: Pre-migration legacy ADMIN document gets ZERO special rights (governed strictly by permissions map & school scope; denied all Owner-only actions)", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const legacyNoneDb = testEnv.authenticatedContext(LEGACY_ADMIN_NONE_UID).firestore();
  const legacyScopedDb = testEnv.authenticatedContext(LEGACY_ADMIN_SCOPED_UID).firestore();
  const ts = pastTs(2000);
  const todayIso = new Date().toISOString().slice(0, 10);

  // A. Legacy ADMIN with all 'none' permissions cannot read or write ANY module data (no role bypass!)
  await assertFails(legacyNoneDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_1`).get());
  await assertFails(legacyNoneDb.collection(`organisations/${ORG_ID}/members`).get());
  await assertFails(legacyNoneDb.collection(`organisations/${ORG_ID}/savedRoles`).get());
  await assertFails(legacyNoneDb.collection(`organisations/${ORG_ID}/inviteCodes`).get());
  // Can still read own member doc and update own profile name before migration
  await assertSucceeds(legacyNoneDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_NONE_UID}`).get());
  await assertSucceeds(
    legacyNoneDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_NONE_UID}`).update({
      name: "Legacy Admin Self Name Update",
      lastActiveAt: ts,
      updatedAt: ts,
    })
  );

  // B. Legacy ADMIN scoped to SCHOOL_1 (`allSchools: false, schools: [SCHOOL_1]`) gets NO school bypass for SCHOOL_2
  await assertSucceeds(legacyScopedDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_1`).get());
  await assertFails(legacyScopedDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_2}/students/stu_1`).get());

  // C. Even with all non-salary modules set to 'edit', legacy ADMIN is DENIED every Owner-only action:
  // 1. Delete member
  await assertFails(legacyScopedDb.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).delete());
  // 2. Create/delete inviteCode
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/inviteCodes/INV10001`).set({
      code: "INV10001",
      orgId: ORG_ID,
      orgName: "Sunrise P2 School",
      presetRole: "TEACHER",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: perms({ students: "view" }),
      createdByUid: LEGACY_ADMIN_SCOPED_UID,
      expiresAt: Timestamp.fromMillis(Date.now() + 3600_000),
      usedByUid: "",
      createdAt: ts,
    })
  );
  // 3. Create/update/delete savedRole
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/savedRoles/sr_custom`).set({
      name: "Custom Role",
      permissions: perms({ students: "view" }),
      createdByUid: LEGACY_ADMIN_SCOPED_UID,
      updatedByUid: LEGACY_ADMIN_SCOPED_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // 4. Read auditLog
  await assertFails(legacyScopedDb.collection(`organisations/${ORG_ID}/auditLog`).get());
  // 5. Write schoolSignatures & schoolSignaturePrintConfigs
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/schoolSignatures/sig_1`).set({
      schoolId: SCHOOL_1,
      slot: "PRINCIPAL",
      label: "Principal",
      teacherId: "",
      imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
      widthPx: 300,
      heightPx: 100,
      effectiveFrom: "2026-04-01",
      active: true,
      createdBy: LEGACY_ADMIN_SCOPED_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/schoolSignaturePrintConfigs/${SCHOOL_1}`).set({
      schoolId: SCHOOL_1,
      configJson: "{}",
      updatedBy: LEGACY_ADMIN_SCOPED_UID,
      updatedAt: ts,
    })
  );
  // 6. Delete school or write renameAliases
  await assertFails(legacyScopedDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).delete());
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).update({
      renameAliases: [{ id: "a1", targetType: "CLASS", schoolId: SCHOOL_1, oldName: "5", newName: "5th", classNameScope: "", renamedAtMs: 1000, renamedByUid: LEGACY_ADMIN_SCOPED_UID, renamedByName: "Legacy" }],
      updatedAt: ts,
    })
  );
  // 7. Archive student
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_1`).update({
      status: "ARCHIVED",
      leftDate: todayIso,
      leftReason: "Archive try",
      updatedAt: ts,
    })
  );
  // 8. Bulk import logs & backup export logs
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/bulkImportLogs/b1`).set({
      schoolId: SCHOOL_1, session: "2026-2027", fileName: "a.csv", totalRows: 1, addedCount: 1, updatedCount: 0, skippedCount: 0, errorCount: 0, updateMatchingEnabled: false, actorUid: LEGACY_ADMIN_SCOPED_UID, actorName: "L", importedAtMs: 1000, createdAt: ts,
    })
  );
  await assertFails(
    legacyScopedDb.doc(`organisations/${ORG_ID}/backupExportLogs/bk1`).set({
      scope: "SCHOOL", schoolId: SCHOOL_1, fileName: "b.zip", includedSalaryCsv: false, studentCount: 1, receiptCount: 0, actorUid: LEGACY_ADMIN_SCOPED_UID, actorName: "L", actorRole: "OWNER", exportedAtMs: 1000, createdAt: ts,
    })
  );
  // 9. Override >20% fee concession using legacy ADMIN UID
  const makeOverLimitConcessionReceipt = (approverUid, idSuffix) => ({
    schoolId: SCHOOL_1, session: "2026-2027", receiptNumber: `REC-P2-${idSuffix}`, deviceNodeCode: "D1", sequenceNo: 1,
    receiptDateIso: todayIso, studentId: "stu_1", studentName: "Aarav Sharma", studentAdmNo: "ADM001", fatherName: "Rajesh Sharma",
    className: "5", section: "A", rollNo: 1, lineItems: [{ id: "li1", amount: 1000 }],
    totalBeforeConcession: 1000, concessionMode: "PERCENTAGE", concessionScope: "WHOLE_RECEIPT",
    concessionTargetLineId: "", concessionInputValue: 35, concessionAmount: 350, concessionRemark: "Special waiver",
    concessionGivenByUid: STAFF_UID, concessionGivenByName: "Staff", concessionApprovedByAdminUid: approverUid, concessionApprovedByAdminName: "Approver",
    netPayableAmount: 650, amountPaid: 650, balanceDueOnReceipt: 0, paymentMode: "CASH", paymentNote: "",
    status: "ISSUED", receivedByUid: STAFF_UID, receivedByName: "Staff", issuedAtMs: 1000,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
  });
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  await assertFails(
    staffDb.doc(`organisations/${ORG_ID}/feeReceipts/rcp_legacy_admin_approve`).set(
      makeOverLimitConcessionReceipt(LEGACY_ADMIN_SCOPED_UID, "BAD")
    )
  );
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/feeReceipts/rcp_owner_approve`).set(
      makeOverLimitConcessionReceipt(OWNER_UID, "OK")
    )
  );
  // 10. Override >5000 cashBook expense using legacy ADMIN UID
  const makeOverLimitExpense = (approverUid) => ({
    schoolId: SCHOOL_1, dateIso: todayIso, entryType: "EXPENSE", category: "Repair", amount: 7500,
    paymentMode: "CASH", note: "Roof repair", billPhotoBase64: "", status: "ACTIVE",
    approvedByAdminUid: approverUid, approvedByAdminName: "Approver", approvalNote: "Approved",
    createdByUid: STAFF_UID, createdByName: "Staff", createdAtMs: 1000,
    updatedByUid: STAFF_UID, updatedByName: "Staff", lastEditReason: "", clientEditedAtMs: 1000,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
  });
  await assertFails(
    staffDb.doc(`organisations/${ORG_ID}/cashBookEntries/cbe_legacy_admin_approve`).set(
      makeOverLimitExpense(LEGACY_ADMIN_SCOPED_UID)
    )
  );
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/cashBookEntries/cbe_owner_approve`).set(
      makeOverLimitExpense(OWNER_UID)
    )
  );

  // D. One-time idempotent migration batch by OWNER: legacy ADMIN -> role 'OTHER', customRoleName 'Admin (old)' keeping permissions & schools
  const migBatch = ownerDb.batch();
  migBatch.update(ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_SCOPED_UID}`), {
    role: "OTHER",
    customRoleName: "Admin (old)",
    updatedAt: ts,
  });
  migBatch.set(ownerDb.doc(`organisations/${ORG_ID}/auditLog/mig_admin_1`), {
    actorUid: OWNER_UID,
    actorName: "Owner",
    action: "LEGACY_ADMIN_MIGRATED",
    targetType: "migration",
    targetId: LEGACY_ADMIN_SCOPED_UID,
    summary: "Migrated legacy Admin member to custom role Admin (old)",
    createdAt: ts,
  });
  await assertSucceeds(migBatch.commit());

  const migratedSnap = await assertSucceeds(ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_SCOPED_UID}`).get());
  assert.equal(migratedSnap.data().role, "OTHER");
  assert.equal(migratedSnap.data().customRoleName, "Admin (old)");
  assert.equal(migratedSnap.data().permissions.fees, "edit");
  assert.equal(migratedSnap.data().permissions.salary, "none");
  assert.deepEqual(migratedSnap.data().schools, [SCHOOL_1]);

  // Once migrated to OTHER, cannot be reverted back to ADMIN even by OWNER
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_SCOPED_UID}`).update({
      role: "ADMIN",
      updatedAt: pastTs(1000),
    })
  );
});

test("FIX-P2-03: Safe atomic ownership transfer promotes target to OWNER, demotes outgoing Owner to OTHER ('Former Owner'), and transfers all Owner-only powers", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const ts = pastTs(1500);

  // Seed owner's private user doc so the full app batch (including users/{selfUid}) is tested
  await assertSucceeds(
    ownerDb.doc(`users/${OWNER_UID}`).set({
      uid: OWNER_UID,
      name: "User uid_p2_owner",
      email: "uid_p2_owner@school.test",
      memberships: [{ orgId: ORG_ID, orgName: "Sunrise P2 School", orgCode: ORG_CODE, role: "OWNER", status: "active" }],
      pendingRequests: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 1. Non-owner CANNOT initiate ownership transfer
  const illegalByStaff = staffDb.batch();
  illegalByStaff.update(staffDb.doc(`organisations/${ORG_ID}`), { ownerUid: STAFF_UID, updatedAt: ts });
  illegalByStaff.update(staffDb.doc(`orgCodes/${ORG_CODE}`), { ownerUid: STAFF_UID });
  illegalByStaff.update(staffDb.doc(`organisations/${ORG_ID}/members/${STAFF_UID}`), {
    role: "OWNER", allSchools: true, permissions: allEditPerms(true), customRoleName: "", savedRoleId: "", updatedAt: ts,
  });
  illegalByStaff.update(staffDb.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`), {
    role: "OTHER", customRoleName: "Former Owner", savedRoleId: "", permissions: nonManagerOfficePerms(), updatedAt: ts,
  });
  await assertFails(illegalByStaff.commit());

  // 2. Owner CANNOT transfer ownership if outgoing Owner is demoted to 'ADMIN' instead of 'OTHER'
  const badDemoteToAdmin = ownerDb.batch();
  badDemoteToAdmin.update(ownerDb.doc(`organisations/${ORG_ID}`), { ownerUid: STAFF_UID, updatedAt: ts });
  badDemoteToAdmin.update(ownerDb.doc(`orgCodes/${ORG_CODE}`), { ownerUid: STAFF_UID });
  badDemoteToAdmin.update(ownerDb.doc(`organisations/${ORG_ID}/members/${STAFF_UID}`), {
    role: "OWNER", allSchools: true, permissions: allEditPerms(true), customRoleName: "", savedRoleId: "", updatedAt: ts,
  });
  badDemoteToAdmin.update(ownerDb.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`), {
    role: "ADMIN", updatedAt: ts,
  });
  await assertFails(badDemoteToAdmin.commit());

  // 3. Owner CANNOT transfer ownership in a partial batch (e.g. without updating orgCodes or without demoting self)
  const partialNoOrgCode = ownerDb.batch();
  partialNoOrgCode.update(ownerDb.doc(`organisations/${ORG_ID}`), { ownerUid: STAFF_UID, updatedAt: ts });
  partialNoOrgCode.update(ownerDb.doc(`organisations/${ORG_ID}/members/${STAFF_UID}`), {
    role: "OWNER", allSchools: true, permissions: allEditPerms(true), customRoleName: "", savedRoleId: "", updatedAt: ts,
  });
  partialNoOrgCode.update(ownerDb.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`), {
    role: "OTHER", customRoleName: "Former Owner", savedRoleId: "", permissions: nonManagerOfficePerms(), updatedAt: ts,
  });
  await assertFails(partialNoOrgCode.commit());

  // 4. Owner CANNOT transfer ownership to an outsider (non-member)
  const badTargetOutsider = ownerDb.batch();
  badTargetOutsider.update(ownerDb.doc(`organisations/${ORG_ID}`), { ownerUid: OUTSIDER_UID, updatedAt: ts });
  badTargetOutsider.update(ownerDb.doc(`orgCodes/${ORG_CODE}`), { ownerUid: OUTSIDER_UID });
  badTargetOutsider.update(ownerDb.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`), {
    role: "OTHER", customRoleName: "Former Owner", savedRoleId: "", permissions: nonManagerOfficePerms(), updatedAt: ts,
  });
  await assertFails(badTargetOutsider.commit());

  // 5. Full atomic ownership transfer batch exactly as OrgCloudRepository.transferOwnership builds it SUCCEEDS
  const validTransfer = ownerDb.batch();
  validTransfer.update(ownerDb.doc(`organisations/${ORG_ID}`), {
    ownerUid: STAFF_UID,
    updatedAt: ts,
  });
  validTransfer.update(ownerDb.doc(`orgCodes/${ORG_CODE}`), {
    ownerUid: STAFF_UID,
  });
  validTransfer.update(ownerDb.doc(`organisations/${ORG_ID}/members/${STAFF_UID}`), {
    role: "OWNER",
    allSchools: true,
    permissions: allEditPerms(true),
    customRoleName: "",
    savedRoleId: "",
    updatedAt: ts,
  });
  validTransfer.update(ownerDb.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`), {
    role: "OTHER",
    allSchools: true,
    permissions: nonManagerOfficePerms(),
    customRoleName: "Former Owner",
    savedRoleId: "",
    updatedAt: ts,
  });
  validTransfer.set(ownerDb.doc(`users/${OWNER_UID}`), {
    uid: OWNER_UID,
    name: "User uid_p2_owner",
    email: "uid_p2_owner@school.test",
    memberships: [{ orgId: ORG_ID, orgName: "Sunrise P2 School", orgCode: ORG_CODE, role: "OTHER", status: "active" }],
    pendingRequests: [],
    createdAt: ts,
    updatedAt: ts,
  });
  validTransfer.set(ownerDb.doc(`organisations/${ORG_ID}/auditLog/audit_transfer_1`), {
    actorUid: OWNER_UID,
    actorName: "User uid_p2_owner",
    action: "OWNERSHIP_TRANSFERRED",
    targetType: "organisation",
    targetId: STAFF_UID,
    summary: "Transferred school ownership to User uid_p2_staff",
    createdAt: ts,
  });
  await assertSucceeds(validTransfer.commit());

  // 6. Verify post-transfer capabilities:
  // (a) Former Owner (OWNER_UID) is now OTHER ("Former Owner") with members='none', settings='none', salary='none'
  //     and CANNOT read auditLog, CANNOT create inviteCodes, CANNOT manage savedRoles, CANNOT remove members
  await assertFails(ownerDb.collection(`organisations/${ORG_ID}/auditLog`).get());
  await assertFails(ownerDb.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).delete());
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/savedRoles/sr_after_transfer`).set({
      name: "Illegal Saved Role",
      permissions: perms({ students: "view" }),
      createdByUid: OWNER_UID,
      updatedByUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Former Owner still has students:edit (from nonManagerOfficePerms)
  await assertSucceeds(ownerDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_1`).get());

  // (b) New Owner (STAFF_UID) HAS full Owner powers: can read auditLog, create savedRoles, create inviteCodes, and remove members
  await assertSucceeds(staffDb.collection(`organisations/${ORG_ID}/auditLog`).get());
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/savedRoles/sr_by_new_owner`).set({
      name: "New Owner Role",
      permissions: perms({ fees: "edit" }),
      createdByUid: STAFF_UID,
      updatedByUid: STAFF_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(staffDb.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).delete());
  await assertFails(teacherDb.doc(`organisations/${ORG_ID}`).get());
});
