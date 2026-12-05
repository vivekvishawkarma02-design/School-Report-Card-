/**
 * FIX-P1 PART 1 — Exhaustive Owner Write Audit + 7-Actor Security Regression Suite.
 *
 * Tests EVERY repository write function across all 14 cloud repositories as OWNER,
 * using the exact field names, value types, timestamps, and multi-document batches
 * produced by the Android app.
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
const FieldValue = firebaseCompat.firestore.FieldValue;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = process.env.RULES_FILE || path.join(__dirname, "firestore.rules");
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_fixp1";
const ORG_CODE = "fixp1-school";
const SCHOOL_1 = "sch_fixp1_01";
const SCHOOL_2 = "sch_fixp1_02";
const SESSION = "2026-27";
const TODAY_ISO = new Date().toISOString().slice(0, 10);
const TODAY_EPOCH_DAY = Math.floor(Date.now() / 86400000);

const OWNER_UID = "uid_owner_p1";
const LEGACY_OWNER_UID = "uid_owner_legacy";
const TEACHER_UID = "uid_teacher_p1";
const FEE_CLERK_UID = "uid_feeclerk_p1";
const VIEW_ONLY_UID = "uid_viewonly_p1";
const NONE_UID = "uid_none_p1";
const PENDING_UID = "uid_pending_p1";
const PENDING_2_UID = "uid_pending_p2";
const PENDING_3_UID = "uid_pending_p3";
const PENDING_4_UID = "uid_pending_p4";
const REMOVED_REJOIN_UID = "uid_removed_rejoin";
const LEGACY_REQ_UID = "uid_legacy_req";
const OUTSIDER_UID = "uid_outsider_p1";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function perms(overrides = {}, defaultLevel = "none") {
  const out = {};
  for (const k of ALL_MODULES) out[k] = defaultLevel;
  return { ...out, ...overrides };
}

function ownerPerms() {
  return perms({ resultAnalysis: "view" }, "edit");
}

function legacyOwnerPerms8() {
  return {
    students: "edit",
    marks: "edit",
    coScholastic: "edit",
    reports: "edit",
    timetable: "edit",
    teachers: "edit",
    settings: "edit",
    members: "edit",
  };
}

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function futureTs(msAhead = 3600_000) {
  return Timestamp.fromMillis(Date.now() + msAhead);
}

const VALID_PNG_B64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

let testEnv;

function dbFor(uid) {
  return testEnv.authenticatedContext(uid, { email: `${uid}@test.local`, email_verified: true }).firestore();
}

function orgRefOf(db, orgId = ORG_ID) {
  return db.collection("organisations").doc(orgId);
}

function makeMemberDoc(uid, role, permissions, extra = {}) {
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@test.local`,
    mobile: "9876543210",
    role,
    status: "active",
    allSchools: role === "OWNER" || role === "ADMIN",
    schools: role === "OWNER" || role === "ADMIN" ? [] : [SCHOOL_1],
    permissions,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    lastActiveAt: pastTs(10000),
    createdAt: pastTs(60000),
    updatedAt: pastTs(10000),
    ...extra,
  };
}

function makeSchoolDoc(schoolId = SCHOOL_1, name = "Demo Primary School") {
  return {
    schoolKey: schoolId,
    name,
    address: "Main Road",
    mobile: "9876543210",
    email: "school@test.local",
    logoBase64: "",
    active: true,
    classGroups: [{ id: "grp_p", name: "Primary", shortLabel: "1-5", sortOrder: 1, subjects: ["Math", "English"] }],
    classes: [{ id: "cls_1", classGroupId: "grp_p", name: "Class 1", sortOrder: 1 }],
    createdAt: pastTs(60000),
    updatedAt: pastTs(10000),
  };
}

function makeOrgDoc(ownerUid = OWNER_UID, code = ORG_CODE) {
  return {
    name: "Fix P1 Academy",
    code,
    ownerUid,
    contactMobile: "9876543210",
    contactEmail: "owner@test.local",
    settings: {
      currentSession: SESSION,
      sessionsCsv: "2025-26,2026-27",
      passPercent: 33,
      showPhotoAndAdmOnAnnual: true,
      showClassRank: false,
      lastBackupEpochMs: 0,
    },
    createdAt: pastTs(60000),
    updatedAt: pastTs(10000),
  };
}

function makeStudentDoc(schoolId = SCHOOL_1, overrides = {}) {
  return {
    schoolId,
    classId: "cls_1",
    session: SESSION,
    admNo: "ADM001",
    name: "Aarav Sharma",
    fatherName: "Rajesh Sharma",
    motherName: "Sunita Sharma",
    dob: "2015-05-12",
    mobile: "9876543210",
    secondMobile: "",
    address: "123 Street",
    photoBase64: "",
    className: "Class 1",
    section: "A",
    rollNo: 1,
    admissionDate: "2026-04-01",
    previousSchool: "",
    siblingGroupId: "",
    usesTransport: false,
    transportRouteId: "",
    transportRouteName: "",
    transportStopId: "",
    transportStopName: "",
    transportTripType: "BOTH_WAYS",
    transportMonthlyAmount: 0,
    transportStartMonth: "",
    transportEndMonth: "",
    transportFeeOverridden: false,
    transportOverrideRemark: "",
    transportPriorMonthlyAmount: 0,
    transportFeeEffectiveFromMonth: "",
    status: "ACTIVE",
    leftDate: "",
    leftReason: "",
    sample: false,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
    ...overrides,
  };
}

function makeAuditDoc(actorUid, targetType, targetId, summary, schoolId = null) {
  const doc = {
    actorUid,
    actorName: "School Owner",
    action: "TEST_ACTION",
    targetType,
    targetId,
    summary,
    createdAt: FieldValue.serverTimestamp(),
  };
  if (schoolId) doc.schoolId = schoolId;
  return doc;
}

async function seedBaseOrg() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const org = db.collection("organisations").doc(ORG_ID);
    await db.collection("orgCodes").doc(ORG_CODE).set({
      orgId: ORG_ID,
      name: "Fix P1 Academy",
      ownerUid: OWNER_UID,
      createdAt: pastTs(60000),
    });
    await org.set(makeOrgDoc(OWNER_UID, ORG_CODE));
    await db.collection("users").doc(OWNER_UID).set({
      uid: OWNER_UID,
      name: "School Owner",
      email: "owner@test.local",
      memberships: [{ orgId: ORG_ID, orgName: "Fix P1 Academy", orgCode: ORG_CODE, role: "OWNER", status: "active" }],
      pendingRequests: [],
      createdAt: pastTs(60000),
      updatedAt: pastTs(10000),
    });
    await org.collection("schools").doc(SCHOOL_1).set(makeSchoolDoc(SCHOOL_1, "Primary Wing"));
    await org.collection("schools").doc(SCHOOL_2).set(makeSchoolDoc(SCHOOL_2, "Senior Wing"));

    // Seed 7 actor roles
    await org.collection("members").doc(OWNER_UID).set(makeMemberDoc(OWNER_UID, "OWNER", ownerPerms()));
    await org.collection("members").doc(TEACHER_UID).set(makeMemberDoc(TEACHER_UID, "TEACHER", perms({
      students: "view", marks: "edit", coScholastic: "edit", reports: "view",
      timetable: "view", attendance: "edit", classDiary: "edit", studentRemarks: "edit",
    })));
    await org.collection("members").doc(FEE_CLERK_UID).set(makeMemberDoc(FEE_CLERK_UID, "OTHER", perms({
      students: "view", fees: "edit", cashBook: "edit", stock: "edit",
    }), { customRoleName: "Fee Clerk" }));
    await org.collection("members").doc(VIEW_ONLY_UID).set(makeMemberDoc(VIEW_ONLY_UID, "OTHER", perms({
      resultAnalysis: "view",
    }, "view")));
    await org.collection("members").doc(NONE_UID).set(makeMemberDoc(NONE_UID, "OTHER", perms()));

    // Pending join requests
    const reqBase = (uid, name, role = "TEACHER") => ({
      uid,
      name,
      email: `${uid}@test.local`,
      phone: "9876500001",
      message: "Please approve",
      requestedRole: role,
      status: "pending",
      rejectionReason: "",
      createdAt: pastTs(30000),
      updatedAt: pastTs(30000),
    });
    await org.collection("joinRequests").doc(PENDING_UID).set(reqBase(PENDING_UID, "Ramesh Teacher", "TEACHER"));
    await org.collection("joinRequests").doc(PENDING_2_UID).set(reqBase(PENDING_2_UID, "Sita Office", "OFFICE_OPERATOR"));
    await org.collection("joinRequests").doc(PENDING_3_UID).set(reqBase(PENDING_3_UID, "Mohan Clerk", "OTHER"));
    await org.collection("joinRequests").doc(PENDING_4_UID).set(reqBase(PENDING_4_UID, "Kiran Staff", "OTHER"));

    // Re-approving a previously removed member whose member doc still exists with status='removed'
    await org.collection("members").doc(REMOVED_REJOIN_UID).set(
      makeMemberDoc(REMOVED_REJOIN_UID, "TEACHER", perms(), { status: "removed" })
    );
    await org.collection("joinRequests").doc(REMOVED_REJOIN_UID).set(reqBase(REMOVED_REJOIN_UID, "Rejoin Teacher", "TEACHER"));

    // Legacy join request (pre-J1: no phone, no rejectionReason, reviewedByUid = null)
    await org.collection("joinRequests").doc(LEGACY_REQ_UID).set({
      uid: LEGACY_REQ_UID,
      name: "Legacy Applicant",
      email: "legacy@test.local",
      message: "Old request",
      requestedRole: "OTHER",
      status: "pending",
      reviewedByUid: null,
      createdAt: pastTs(90000),
      updatedAt: pastTs(90000),
    });

    // Seed teacher + student for downstream tests
    await org.collection("teachers").doc("tchr_unlinked_01").set({
      name: "Existing Unlinked Teacher",
      mobile: "9999999999",
      email: "",
      photoBase64: "",
      subjects: ["Math"],
      schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 7,
      maxConsecutivePeriods: 3,
      weeklyOffDays: [],
      active: true,
      linkedMemberUid: "",
      createdAt: pastTs(30000),
      updatedAt: pastTs(30000),
    });
    await org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_01").set(
      makeStudentDoc(SCHOOL_1, { createdAt: pastTs(30000), updatedAt: pastTs(30000) })
    );
  });
}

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
  await seedBaseOrg();
});

// =============================================================================
// PART A: J1 — JOIN APPROVALS, ROLES, PERMISSIONS, TEACHER LINK, INVITES
// =============================================================================
test("OWNER J1-01: approveJoinRequest as TEACHER + createTeacherDirectoryEntry + teacherScopes + school classTeacherNames + auditLog", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const batch = db.batch();
  batch.set(org.collection("members").doc(PENDING_UID), {
    uid: PENDING_UID,
    name: "Ramesh Teacher",
    email: `${PENDING_UID}@test.local`,
    mobile: "9876500001",
    role: "TEACHER",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ students: "view", marks: "edit", attendance: "edit", classDiary: "edit" }),
    teacherProfileCompleted: false,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    lastActiveAt: FieldValue.serverTimestamp(),
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  batch.update(org.collection("joinRequests").doc(PENDING_UID), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(batch.commit());
  await assertSucceeds(org.collection("auditLog").doc("log_j1_approve_t").set(makeAuditDoc(OWNER_UID, "member", PENDING_UID, "Approved Ramesh Teacher as Teacher")));

  // Follow-up teacher directory entry created by SchoolViewModel.approveJoinRequest
  const teacherDocId = `tchr_member_${PENDING_UID}`;
  await assertSucceeds(org.collection("teachers").doc(teacherDocId).set({
    name: "Ramesh Teacher",
    mobile: "9876500001",
    email: `${PENDING_UID}@test.local`,
    photoBase64: "",
    subjects: [],
    schoolIds: [SCHOOL_1],
    maxPeriodsPerDay: 7,
    maxConsecutivePeriods: 3,
    weeklyOffDays: [],
    active: true,
    linkedMemberUid: PENDING_UID,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("teacherScopes").doc(PENDING_UID).set({
    uid: PENDING_UID,
    teacherId: teacherDocId,
    teacherName: "Ramesh Teacher",
    assignedClassSectionSubjects: [`${SCHOOL_1}|Class 1|A|Math`],
    classTeacherSections: [`${SCHOOL_1}|Class 1|A`],
    updatedByUid: OWNER_UID,
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("schools").doc(SCHOOL_1).update({
    classTeacherNamesBySection: { "Class 1|A": "Ramesh Teacher" },
    updatedAt: FieldValue.serverTimestamp(),
  }));
});

test("OWNER J1-02: approveJoinRequest as OFFICE_OPERATOR, Fee Clerk (OTHER), Other + link existing teacher", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);

  // Office Staff
  const b1 = db.batch();
  b1.set(org.collection("members").doc(PENDING_2_UID), makeMemberDoc(PENDING_2_UID, "OFFICE_OPERATOR", perms({
    students: "edit", marks: "edit", fees: "edit", cashBook: "edit",
  }), { lastActiveAt: FieldValue.serverTimestamp(), createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }));
  b1.update(org.collection("joinRequests").doc(PENDING_2_UID), {
    status: "approved", reviewedByUid: OWNER_UID, rejectionReason: "", updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(b1.commit());

  // Fee Clerk
  const b2 = db.batch();
  b2.set(org.collection("members").doc(PENDING_3_UID), makeMemberDoc(PENDING_3_UID, "OTHER", perms({
    students: "view", fees: "edit", cashBook: "edit",
  }), { customRoleName: "Fee Clerk", lastActiveAt: FieldValue.serverTimestamp(), createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }));
  b2.update(org.collection("joinRequests").doc(PENDING_3_UID), {
    status: "approved", reviewedByUid: OWNER_UID, rejectionReason: "", updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(b2.commit());

  // Link existing teacher doc
  await assertSucceeds(org.collection("teachers").doc("tchr_unlinked_01").update({
    name: "Existing Unlinked Teacher",
    mobile: "9999999999",
    email: "t@test.local",
    photoBase64: "",
    subjects: ["Math"],
    schoolIds: [SCHOOL_1],
    maxPeriodsPerDay: 7,
    maxConsecutivePeriods: 3,
    weeklyOffDays: [],
    active: true,
    linkedMemberUid: PENDING_3_UID,
    updatedAt: FieldValue.serverTimestamp(),
  }));
});

test("OWNER J1-03: approveJoinRequest for RE-JOINING removed member (existing members doc with status='removed')", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  // Regression check: old buggy batch.set() attempting to overwrite immutable createdAt/uid on existing doc is still denied
  const oldBugBatch = db.batch();
  oldBugBatch.set(org.collection("members").doc(REMOVED_REJOIN_UID), {
    uid: REMOVED_REJOIN_UID,
    name: "Rejoin Teacher",
    email: `${REMOVED_REJOIN_UID}@test.local`,
    mobile: "9876500001",
    role: "TEACHER",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ students: "view", marks: "edit" }),
    teacherProfileCompleted: false,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    lastActiveAt: FieldValue.serverTimestamp(),
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  oldBugBatch.update(org.collection("joinRequests").doc(REMOVED_REJOIN_UID), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertFails(oldBugBatch.commit());

  // Fixed OrgCloudRepository.approveJoinRequest checks existingMemberSnap.exists() and uses batch.update()
  const fixedBatch = db.batch();
  fixedBatch.update(org.collection("members").doc(REMOVED_REJOIN_UID), {
    role: "TEACHER",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ students: "view", marks: "edit" }),
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  fixedBatch.update(org.collection("joinRequests").doc(REMOVED_REJOIN_UID), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(fixedBatch.commit());
});

test("OWNER J1-04: approveJoinRequest for LEGACY joinRequest (reviewedByUid: null, no phone/rejectionReason)", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const batch = db.batch();
  batch.set(org.collection("members").doc(LEGACY_REQ_UID), {
    uid: LEGACY_REQ_UID,
    name: "Legacy Applicant",
    email: "legacy@test.local",
    mobile: "",
    role: "OTHER",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ students: "view" }),
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    lastActiveAt: FieldValue.serverTimestamp(),
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  batch.update(org.collection("joinRequests").doc(LEGACY_REQ_UID), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(batch.commit());
});

test("OWNER J1-05: saveSavedRole (create + update), applySavedRoleToMembers, updateMemberAccess, rejectJoinRequest, removeMember, inviteCodes, deleteSavedRole", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);

  // Create saved role
  const roleRef = org.collection("savedRoles").doc("role_custom_01");
  await assertSucceeds(roleRef.set({
    name: "Accountant",
    permissions: perms({ fees: "edit", cashBook: "edit", salary: "view" }),
    createdByUid: OWNER_UID,
    updatedByUid: OWNER_UID,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("auditLog").doc("log_sr_create").set(makeAuditDoc(OWNER_UID, "savedRole", "role_custom_01", "Created saved role 'Accountant'")));

  // Update saved role
  await assertSucceeds(roleRef.update({
    name: "Senior Accountant",
    permissions: perms({ fees: "edit", cashBook: "edit", salary: "edit" }),
    updatedByUid: OWNER_UID,
    updatedAt: FieldValue.serverTimestamp(),
  }));

  // Update member access
  await assertSucceeds(org.collection("members").doc(FEE_CLERK_UID).update({
    role: "OTHER",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ fees: "edit", cashBook: "edit", salary: "edit" }),
    assignedClassSubjects: [],
    customRoleName: "Senior Accountant",
    savedRoleId: "role_custom_01",
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("auditLog").doc("log_acc_upd").set(makeAuditDoc(OWNER_UID, "access", FEE_CLERK_UID, "Updated Fee Clerk access")));

  // Apply saved role to members batch
  const applyBatch = db.batch();
  applyBatch.update(org.collection("members").doc(FEE_CLERK_UID), {
    customRoleName: "Senior Accountant",
    permissions: perms({ fees: "edit", cashBook: "edit", salary: "edit" }),
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(applyBatch.commit());

  // Reject join request
  await assertSucceeds(org.collection("joinRequests").doc(PENDING_4_UID).update({
    status: "rejected",
    reviewedByUid: OWNER_UID,
    rejectionReason: "Wrong school",
    updatedAt: FieldValue.serverTimestamp(),
  }));

  // Create & delete invite code
  await assertSucceeds(org.collection("inviteCodes").doc("ABCD1234").set({
    code: "ABCD1234",
    orgId: ORG_ID,
    orgName: "Fix P1 Academy",
    presetRole: "TEACHER",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: perms({ marks: "edit" }),
    createdByUid: OWNER_UID,
    expiresAt: futureTs(24 * 3600_000),
    usedByUid: "",
    createdAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("auditLog").doc("log_inv_c").set(makeAuditDoc(OWNER_UID, "invite", "ABCD1234", "Created invite")));
  await assertSucceeds(org.collection("inviteCodes").doc("ABCD1234").delete());

  // Remove member & delete saved role
  await assertSucceeds(org.collection("members").doc(NONE_UID).delete());
  await assertSucceeds(roleRef.delete());
});

// =============================================================================
// PART B: S1 — SIGNATURES & SCHOOL SEAL BATCH WRITES AS OWNER
// =============================================================================
test("OWNER S1-01: uploadOrReplaceSignature (upload, replace, deactivate) + saveSchoolSignaturePrintConfig (create + update) + list", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();

  // 1. First upload Principal signature (exact SignatureRepository batch)
  const b1 = db.batch();
  const sig1Id = `sig_${SCHOOL_1}_principal_1700000000001_abcd1234`;
  b1.set(org.collection("schoolSignatures").doc(sig1Id), {
    schoolId: SCHOOL_1,
    slot: "PRINCIPAL",
    label: "Principal",
    teacherId: "",
    imageBase64: VALID_PNG_B64,
    widthPx: 300,
    heightPx: 120,
    effectiveFrom: "2026-04-01",
    active: true,
    createdBy: OWNER_UID,
    createdAt: ts,
  });
  b1.set(org.collection("auditLog").doc("audit_sig_1"), {
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "SIGNATURE_UPLOADED",
    targetType: "schoolSignature",
    targetId: sig1Id,
    summary: "Uploaded Principal 'Principal' effective from 2026-04-01 (300x120 px)",
    schoolId: SCHOOL_1,
    createdAt: ts,
  });
  await assertSucceeds(b1.commit());

  // 2. Upload School Seal
  const bSeal = db.batch();
  const sealId = `sig_${SCHOOL_1}_school_seal_1700000000002_abcd1235`;
  bSeal.set(org.collection("schoolSignatures").doc(sealId), {
    schoolId: SCHOOL_1,
    slot: "SCHOOL_SEAL",
    label: "School Seal",
    teacherId: "",
    imageBase64: VALID_PNG_B64,
    widthPx: 420,
    heightPx: 420,
    effectiveFrom: "2026-04-01",
    active: true,
    createdBy: OWNER_UID,
    createdAt: ts,
  });
  bSeal.set(org.collection("auditLog").doc("audit_sig_seal"), {
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "SIGNATURE_UPLOADED",
    targetType: "schoolSignature",
    targetId: sealId,
    summary: "Uploaded School Seal effective from 2026-04-01 (420x420 px)",
    schoolId: SCHOOL_1,
    createdAt: ts,
  });
  await assertSucceeds(bSeal.commit());

  // 3. Replace Principal signature (deactivate old + create new + auditLog)
  const b2 = db.batch();
  const sig2Id = `sig_${SCHOOL_1}_principal_1700000000003_abcd1236`;
  b2.update(org.collection("schoolSignatures").doc(sig1Id), { active: false });
  b2.set(org.collection("schoolSignatures").doc(sig2Id), {
    schoolId: SCHOOL_1,
    slot: "PRINCIPAL",
    label: "Principal",
    teacherId: "",
    imageBase64: VALID_PNG_B64,
    widthPx: 320,
    heightPx: 110,
    effectiveFrom: "2026-05-01",
    active: true,
    createdBy: OWNER_UID,
    createdAt: ts,
  });
  b2.set(org.collection("auditLog").doc("audit_sig_2"), {
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "SIGNATURE_REPLACED",
    targetType: "schoolSignature",
    targetId: sig2Id,
    summary: "Replaced Principal 'Principal'",
    schoolId: SCHOOL_1,
    createdAt: ts,
  });
  await assertSucceeds(b2.commit());

  // 4. Deactivate signature
  const b3 = db.batch();
  b3.update(org.collection("schoolSignatures").doc(sig2Id), { active: false });
  b3.set(org.collection("auditLog").doc("audit_sig_deact"), {
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "SIGNATURE_DEACTIVATED",
    targetType: "schoolSignature",
    targetId: sig2Id,
    summary: "Deactivated Principal",
    schoolId: SCHOOL_1,
    createdAt: ts,
  });
  await assertSucceeds(b3.commit());

  // 5. Save print config (create + update)
  const bCfg1 = db.batch();
  bCfg1.set(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1), {
    schoolId: SCHOOL_1,
    configJson: JSON.stringify({ version: 1, rules: {} }),
    updatedBy: OWNER_UID,
    updatedAt: ts,
  });
  bCfg1.set(org.collection("auditLog").doc("audit_sig_cfg_1"), {
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "SIGNATURE_PRINT_RULES_UPDATED",
    targetType: "schoolSignaturePrintConfig",
    targetId: SCHOOL_1,
    summary: "Updated signature & seal document print rules",
    schoolId: SCHOOL_1,
    createdAt: ts,
  });
  await assertSucceeds(bCfg1.commit());

  // List reads
  await assertSucceeds(org.collection("schoolSignatures").get());
  await assertSucceeds(org.collection("schoolSignaturePrintConfigs").get());
});

// =============================================================================
// PART C: WHOLE-APP AUDIT — EVERY REPOSITORY WRITE FUNCTION AS OWNER
// =============================================================================
test("OWNER AUDIT-01: OrgAcademicRepository — school CRUD, renameAliases + auditLog(class/section/subject), transportBatch audit, student/marks/coScholastic/termInfo", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const sch = org.collection("schools").doc(SCHOOL_1);

  // Create & update school
  await assertSucceeds(org.collection("schools").doc("sch_new_03").set({
    ...makeSchoolDoc("sch_new_03", "Junior Wing"),
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.update({
    name: "Primary Wing Updated",
    address: "New Address",
    mobile: "9999999999",
    email: "p@test.local",
    logoBase64: "",
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.update({
    printClassTeacherNameOnReports: true,
    checkReportCardsReadyBeforeBatch: true,
    openExamsForTeachers: ["UT1", "HALF_YEARLY"],
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.update({
    autoFillReportAttendance: true,
    classTeacherAttendanceEditDaysBack: 7,
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.update({
    renameAliases: [{ targetType: "CLASS", oldName: "Class 1", newName: "Grade 1" }],
    updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(org.collection("schools").doc("sch_new_03").delete());

  // Audit logs written by OrgAcademicRepository
  await assertSucceeds(org.collection("auditLog").doc("log_tr_batch").set(makeAuditDoc(OWNER_UID, "transportBatch", SCHOOL_1, "Bulk updated transport", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_ren_cls").set(makeAuditDoc(OWNER_UID, "class", SCHOOL_1, "Renamed class", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_ren_sec").set(makeAuditDoc(OWNER_UID, "section", SCHOOL_1, "Renamed section", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_ren_sub").set(makeAuditDoc(OWNER_UID, "subject", SCHOOL_1, "Renamed subject", SCHOOL_1)));

  // Student create/update/delete, marks + markEditLogs, coScholastic, termInfo
  await assertSucceeds(sch.collection("students").doc("stu_new").set(makeStudentDoc(SCHOOL_1)));
  await assertSucceeds(sch.collection("students").doc("stu_new").update({ name: "Aarav Updated", updatedAt: FieldValue.serverTimestamp() }));
  await assertSucceeds(sch.collection("students").doc("stu_new").delete());

  await assertSucceeds(sch.collection("marks").doc("m_01").set({
    studentId: "stu_01", schoolId: SCHOOL_1, className: "Class 1", subjectName: "Math",
    componentKey: "T1_UT", rawValue: "18", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: Date.now(), createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.collection("markEditLogs").doc("ml_01").set({
    markDocId: "m_01", studentId: "stu_01", studentName: "Aarav", schoolId: SCHOOL_1,
    className: "Class 1", subjectName: "Math", componentKey: "T1_UT",
    oldValue: "", newValue: "18", editorUid: OWNER_UID, editorName: "Owner",
    clientEditedAtMs: Date.now(), createdAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.collection("coScholastic").doc("co_01").set({
    studentId: "stu_01", schoolId: SCHOOL_1, termNo: 1, areaCode: "ART", grade: "A",
    updatedByUid: OWNER_UID, createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  }));
  await assertSucceeds(sch.collection("termInfo").doc("ti_01").set({
    studentId: "stu_01", schoolId: SCHOOL_1, termNo: 1, daysPresent: 90, workingDays: 100,
    remarks: "Good", promotedTo: "", reportDate: TODAY_ISO, attendanceManualOverride: false,
    updatedByUid: OWNER_UID, createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
  }));
});

test("OWNER AUDIT-02: Phase 4, 5, 6, 7, 8 — teachers, periods, assignments, subjectRules, timetable, leaves, substitutions, undo, teacherAttendance, calendars, studentAttendance", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("periodStructures").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, workingDays: ["MON", "TUE"], slotsByDay: { MON: [] },
    updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("classAssignments").doc("ca_01").set({
    schoolId: SCHOOL_1, className: "Class 1", section: "A", classTeacherId: "tchr_unlinked_01",
    subjectAssignments: [], updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("subjectRules").doc("sr_01").set({
    schoolId: SCHOOL_1, subjectName: "Math", preferredTimeOfDay: "MORNING",
    allowDoublePeriod: false, maxOncePerDay: true, updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("timetableCells").doc("tc_01").set({
    schoolId: SCHOOL_1, session: SESSION, className: "Class 1", section: "A", day: "MON",
    slotId: "p1", subjectName: "Math", teacherId: "tchr_unlinked_01", teacherName: "Existing",
    locked: false, updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("timetableLayouts").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, workingDays: ["MON", "TUE"], slotsByDay: { MON: [] },
    updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("teacherLeaves").doc("lv_01").set({
    teacherId: "tchr_unlinked_01", teacherName: "Existing", startDate: TODAY_ISO, endDate: TODAY_ISO,
    reasonType: "SICK", reasonNote: "Fever", halfDay: false, halfDaySlotIds: [], status: "APPROVED",
    requestedByUid: OWNER_UID, requestedByName: "Owner", approvedByUid: OWNER_UID, approvedByName: "Owner",
    approvedAtMs: now, updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("substitutions").doc("sub_01").set({
    date: TODAY_ISO, day: "MON", schoolId: SCHOOL_1, session: SESSION, className: "Class 1", section: "A",
    slotId: "p1", slotLabel: "P1", startMinutes: 480, endMinutes: 520, subjectName: "Math",
    absentTeacherId: "tchr_unlinked_01", absentTeacherName: "Existing", leaveId: "lv_01",
    substituteTeacherId: "tchr_unlinked_01", substituteTeacherName: "Existing",
    overrideUsed: false, overrideReason: "", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("timetableUndoSnapshots").doc("undo_01").set({
    schoolId: SCHOOL_1, session: SESSION, scopeLabel: "All", classNameFilter: "", sectionFilter: "",
    seedUsed: 1, previousCells: [], affectedCellIds: [], createdByUid: OWNER_UID, createdByName: "Owner",
    createdAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("teacherAttendance").doc("tatt_01").set({
    date: TODAY_ISO, schoolId: SCHOOL_1, teacherId: "tchr_unlinked_01", teacherName: "Existing",
    status: "PRESENT", note: "", linkedLeaveId: "", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("schoolCalendars").doc(`cal_${SCHOOL_1}_2026_27`).set({
    schoolId: SCHOOL_1, session: SESSION, workingDays: ["MON", "TUE", "WED", "THU", "FRI", "SAT"],
    holidays: [], halfWorkingDays: [], workingDayExceptions: [],
    term1StartDate: "2026-04-01", term1EndDate: "2026-09-30",
    term2StartDate: "2026-10-01", term2EndDate: "2027-03-31",
    updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("studentAttendance").doc("satt_01").set({
    schoolId: SCHOOL_1, session: SESSION, className: "Class 1", section: "A", date: TODAY_ISO,
    dateEpochDay: TODAY_EPOCH_DAY, entries: { stu_01: "P" }, presentCount: 1, absentCount: 0,
    leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1,
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("studentAttendanceEditLogs").doc("sattlog_01").set({
    attendanceDocId: "satt_01", schoolId: SCHOOL_1, session: SESSION, className: "Class 1", section: "A",
    date: TODAY_ISO, editorUid: OWNER_UID, editorName: "Owner", summary: "Marked P",
    changes: ["stu_01: P"], clientEditedAtMs: now, createdAt: ts,
  }));
});

test("OWNER AUDIT-03: Phase 9 & Phase 10 — fees, receipts, certificates, cashBook, enquiries", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("feeStructures").doc(`feestr_${SCHOOL_1}_2026_27`).set({
    schoolId: SCHOOL_1, session: SESSION, monthOrder: ["APR", "MAY"],
    chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
    tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [],
    frozenPastCellAmountsByClass: {}, maxConcessionPercentWithoutAdminApproval: 20,
    messageTemplates: {}, updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("studentFeeOverrides").doc("ov_01").set({
    schoolId: SCHOOL_1, session: SESSION, studentId: "stu_01", studentName: "Aarav",
    cellOverrides: {}, remark: "Sibling concession", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("feeReceipts").doc("rcpt_01").set({
    schoolId: SCHOOL_1, session: SESSION, receiptNumber: "RCP-001", deviceNodeCode: "A1",
    sequenceNo: 1, receiptDateIso: TODAY_ISO, studentId: "stu_01", studentName: "Aarav",
    studentAdmNo: "ADM001", fatherName: "Rajesh", className: "Class 1", section: "A", rollNo: 1,
    lineItems: [{ id: "l1", label: "Tuition", amount: 500 }], totalBeforeConcession: 500,
    concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT", concessionTargetLineId: "",
    concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
    concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "",
    concessionApprovedByAdminName: "", netPayableAmount: 500, amountPaid: 500, balanceDueOnReceipt: 0,
    paymentMode: "CASH", paymentNote: "", status: "ISSUED", receivedByUid: OWNER_UID, receivedByName: "Owner",
    issuedAtMs: now, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
    createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("feeMessageSentLogs").doc("fmsg_01").set({
    schoolId: SCHOOL_1, session: SESSION, studentId: "stu_01", studentName: "Aarav",
    className: "Class 1", section: "A", guardianName: "Rajesh", normalizedMobile: "9876543210",
    messageType: "FEE_RECEIPT", contextKey: "rcpt_01", messageText: "Paid Rs. 500",
    channel: "WHATSAPP", sentByUid: OWNER_UID, sentByName: "Owner", sentAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("schoolNotices").doc("not_01").set({
    schoolId: SCHOOL_1, title: "Holiday", bodyText: "Closed tomorrow", noticeDateIso: TODAY_ISO,
    createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("feeAuditLogs").doc("fal_01").set({
    schoolId: SCHOOL_1, session: SESSION, action: "RECEIPT_ISSUED", targetId: "rcpt_01",
    studentId: "stu_01", studentName: "Aarav", summary: "Issued RCP-001",
    actorUid: OWNER_UID, actorName: "Owner", clientCreatedAtMs: now, createdAt: ts,
  }));
  await assertSucceeds(org.collection("schoolCertificates").doc("cert_01").set({
    schoolId: SCHOOL_1, session: SESSION, certificateType: "BONAFIDE", certificateNumber: "BON-001",
    deviceNodeCode: "A1", sequenceNo: 1, issueDateIso: TODAY_ISO, studentId: "stu_01",
    studentName: "Aarav", studentAdmNo: "ADM001", fatherName: "Rajesh", motherName: "Sunita",
    dob: "2015-05-12", className: "Class 1", section: "A", rollNo: 1, admissionDate: "2026-04-01",
    address: "123 Street", reasonForLeaving: "", lastAttendanceDateIso: "", conduct: "Good",
    promotionStatus: "", feeDuesStatus: "Cleared", remarks: "", status: "ISSUED",
    issuedByUid: OWNER_UID, issuedByName: "Owner", issuedAtMs: now,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
    reissuedFromCertId: "", reissuedFromCertNumber: "", createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("cashBookSettings").doc(`cbset_${SCHOOL_1}`).set({
    schoolId: SCHOOL_1, expenseCategories: ["Stationery"], otherIncomeCategories: ["Form Fee"],
    expenseApprovalLimitRs: 5000, defaultOpeningBalanceRs: 0,
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("cashBookEntries").doc("cbe_01").set({
    schoolId: SCHOOL_1, dateIso: TODAY_ISO, entryType: "EXPENSE", category: "Stationery",
    amount: 6000, paymentMode: "CASH", note: "Books", billPhotoBase64: "", status: "ACTIVE",
    approvedByAdminUid: "", approvedByAdminName: "", approvalNote: "",
    createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now,
    updatedByUid: OWNER_UID, updatedByName: "Owner", lastEditReason: "", clientEditedAtMs: now,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("cashBookDayClosings").doc("cbdc_01").set({
    schoolId: SCHOOL_1, dateIso: TODAY_ISO, openingCashBalance: 1000, cashInTotal: 500, cashOutTotal: 200,
    expectedClosingCash: 1300, countedCash: 1300, cashDifference: 0, nonCashInTotal: 0, nonCashOutTotal: 0,
    note: "", closedByUid: OWNER_UID, closedByName: "Owner", closedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("cashBookAuditLogs").doc("cbal_01").set({
    schoolId: SCHOOL_1, action: "EXPENSE_ADDED", targetId: "cbe_01", dateIso: TODAY_ISO,
    amount: 6000, reason: "Books", summary: "Added expense", actorUid: OWNER_UID, actorName: "Owner",
    clientCreatedAtMs: now, createdAt: ts,
  }));
  await assertSucceeds(org.collection("enquirySettings").doc(`enqset_${SCHOOL_1}`).set({
    schoolId: SCHOOL_1, sources: ["Walk-in"], whatsappTemplate: "Hello",
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("admissionEnquiries").doc("enq_01").set({
    schoolId: SCHOOL_1, session: SESSION, childName: "Riya", classWanted: "Class 1",
    guardianName: "Amit", mobile: "9876543210", source: "Walk-in", notes: "",
    enquiryDateIso: TODAY_ISO, nextFollowUpDateIso: TODAY_ISO, status: "NEW", lostReason: "",
    convertedStudentDocId: "", convertedStudentAdmNo: "", convertedAtMs: 0,
    createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now,
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
});

test("OWNER AUDIT-04: Phase 11 — exams, stock (incl. saveUnifiedStockCatalogue create!), transport + auditLog targetTypes", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("examSchedules").doc("ex_01").set({
    schoolId: SCHOOL_1, session: SESSION, examType: "HALF_YEARLY", title: "Half Yearly",
    entries: [], withholdAdmitCardAboveDuesRs: 0, admitCardOverrideStudentIds: [],
    admitCardInstructions: "", createdByUid: OWNER_UID, updatedByUid: OWNER_UID,
    updatedByName: "Owner", clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("examRooms").doc("rm_01").set({
    schoolId: SCHOOL_1, roomName: "Room 101", capacity: 30, active: true,
    updatedByUid: OWNER_UID, clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("examSeatings").doc("seat_01").set({
    schoolId: SCHOOL_1, session: SESSION, examId: "ex_01", allocationMode: "BY_ROLL_NUMBER",
    includedClasses: ["Class 1"], roomIds: ["rm_01"], allocations: [], unallocatedStudentIds: [],
    updatedByUid: OWNER_UID, clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("examInvigilatorDuties").doc("inv_01").set({
    schoolId: SCHOOL_1, session: SESSION, examId: "ex_01", examTitle: "Half Yearly",
    dateIso: TODAY_ISO, startTime: "09:00", endTime: "12:00", roomId: "rm_01", roomName: "Room 101",
    teacherId: "tchr_unlinked_01", teacherUid: "", teacherName: "Existing", assignedManually: true,
    updatedByUid: OWNER_UID, clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("stockTransactions").doc("stk_01").set({
    schoolId: SCHOOL_1, session: SESSION, itemId: "item_1", itemName: "Tie", txType: "STOCK_IN",
    dateIso: TODAY_ISO, quantityDelta: 50, unitCostRs: 40, totalCostRs: 2000, supplier: "ABC",
    reason: "Purchase", createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now, createdAt: ts,
  }));
  await assertSucceeds(org.collection("transportRoutes").doc("rt_01").set({
    schoolId: SCHOOL_1, routeName: "Route 1", vehicleNumber: "UP32AB1234", vehicleType: "BUS",
    seatCapacity: 40, driverName: "Raju", driverPhone: "9876543210", monthlyFeeRs: 800,
    stops: [], active: true, updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("transportVehicleDocuments").doc("tvd_01").set({
    schoolId: SCHOOL_1, routeId: "rt_01", vehicleNumber: "UP32AB1234", docType: "INSURANCE",
    documentNumber: "INS123", expiryDateIso: "2027-04-01", photoBase64: "", note: "",
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("transportSettings").doc(`trset_${SCHOOL_1}`).set({
    schoolId: SCHOOL_1, expenseCategories: ["Diesel"], updatedByUid: OWNER_UID,
    updatedByName: "Owner", clientEditedAtMs: now, updatedAt: ts,
  }));

  // Phase 11 auditLog targetTypes
  await assertSucceeds(org.collection("auditLog").doc("log_p11_ex").set(makeAuditDoc(OWNER_UID, "examSchedule", "ex_01", "Saved exam", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p11_seat").set(makeAuditDoc(OWNER_UID, "examSeating", "seat_01", "Saved seating", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p11_stk").set(makeAuditDoc(OWNER_UID, "stockTransaction", "stk_01", "Stock in", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p11_rt").set(makeAuditDoc(OWNER_UID, "transportRoute", "rt_01", "Saved route", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p11_tvd").set(makeAuditDoc(OWNER_UID, "transportVehicleDocument", "tvd_01", "Saved doc", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p11_ts").set(makeAuditDoc(OWNER_UID, "transportSettings", SCHOOL_1, "Saved transport settings", SCHOOL_1)));

  // Fixed Phase11Repository.saveUnifiedStockCatalogue (CREATE includes createdAt)
  await assertSucceeds(org.collection("feeStructures").doc(`feestr_${SCHOOL_2}_2026_27`).set({
    schoolId: SCHOOL_2, session: SESSION, monthOrder: ["APR", "MAY"],
    chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
    tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [],
    frozenPastCellAmountsByClass: {}, maxConcessionPercentWithoutAdminApproval: 20,
    messageTemplates: {}, updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now,
    createdAt: ts,
    updatedAt: ts,
  }));
});

test("OWNER AUDIT-05: Phase 12 — salaryRuleConfigs, staffSalaryProfiles, salaryMonthlyRecords, staffSalaryAdvances, salaryMonthLocks, salaryAuditLogs", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("salaryRuleConfigs").doc(`salcfg_${SCHOOL_1}`).set({
    schoolId: SCHOOL_1, perDayBasis: "FIXED_30_DAYS", freeLeavesPerMonth: 1,
    halfDayAbsenceWeight: 0.5, halfDayConsumesFreeLeave: true, lateDaysPerHalfDayPenalty: 3,
    fixedPerAbsentDayDeductionRs: 0, defaultAllowances: [], defaultDeductions: [],
    allowTeachersToViewOwnSlips: true, updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("staffSalaryProfiles").doc("prof_01").set({
    staffId: "tchr_unlinked_01", staffName: "Existing", designation: "Teacher",
    isTeachingStaff: true, linkedMemberUid: "", joiningDateIso: "2026-04-01",
    allSchools: false, schoolIds: [SCHOOL_1], primarySchoolId: SCHOOL_1,
    basicMonthlySalaryRs: 15000, allowances: [], fixedDeductions: [], active: true,
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("salaryMonthlyRecords").doc("salrec_01").set({
    schoolId: SCHOOL_1, yearMonth: "2026-04", staffId: "tchr_unlinked_01", staffName: "Existing",
    designation: "Teacher", staffUid: "", joiningDateIso: "2026-04-01",
    workingDaysInMonth: 26, presentDays: 26, absentDays: 0, onLeaveDays: 0, halfDays: 0, lateDays: 0,
    freeLeavesApplied: 0, unpaidAbsenceDays: 0, perDayRateRs: 500, basicSalaryRs: 15000,
    allowances: [], totalAllowancesRs: 0, grossEarningsRs: 15000, attendanceDeductionRs: 0,
    fixedDeductions: [], totalFixedDeductionsRs: 0, advanceDeductionRs: 0, linkedAdvanceIds: [],
    manualAdjustmentRs: 0, adjustmentRemark: "", netPayableRs: 15000, status: "PENDING",
    paidDateIso: "", paymentMode: "CASH", paymentReference: "", teacherSelfViewEnabled: true,
    lastLockOverrideReason: "", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("staffSalaryAdvances").doc("adv_01").set({
    schoolId: SCHOOL_1, staffId: "tchr_unlinked_01", staffName: "Existing", staffUid: "",
    advanceDateIso: TODAY_ISO, principalAmountRs: 5000, monthlyInstalmentRs: 1000,
    repaidAmountRs: 0, repayments: [], paymentMode: "CASH", note: "Advance", status: "ACTIVE",
    createdByUid: OWNER_UID, createdByName: "Owner", updatedByUid: OWNER_UID,
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("salaryMonthLocks").doc(`sallock_${SCHOOL_1}_2026-04`).set({
    schoolId: SCHOOL_1, yearMonth: "2026-04", locked: true, lockedByUid: OWNER_UID,
    lockedByName: "Owner", lockedAtMs: now, note: "Closed", updatedByUid: OWNER_UID,
    clientEditedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("salaryAuditLogs").doc("sallog_01").set({
    schoolId: SCHOOL_1, yearMonth: "2026-04", staffId: "tchr_unlinked_01", staffName: "Existing",
    action: "SALARY_PAID", reason: "", summary: "Paid", amountRs: 15000,
    actorUid: OWNER_UID, actorName: "Owner", clientCreatedAtMs: now, createdAt: ts,
  }));
});

test("OWNER AUDIT-06: Phase 14 — schoolClassOrders, sessionTransitions + feeStructures/overrides copy batches, promotionRecords, bulkImportLogs, backupExportLogs", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("schoolClassOrders").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, orderedClassNames: ["Class 1", "Class 2"],
    updatedByUid: OWNER_UID, updatedByName: "Owner", clientEditedAtMs: now, updatedAt: ts,
  }));

  const baseTransition = {
    schoolId: SCHOOL_1, fromSession: "2026-27", toSession: "2027-28",
    startDateIso: "2027-04-01", endDateIso: "2028-03-31", status: "IN_PROGRESS",
    copyOptions: { copyFeeStructure: true, copySchoolCalendar: true },
    totalStudentsEvaluated: 1, promotedCount: 1, gracePromotedCount: 0, detainedCount: 0,
    leftCount: 0, passedOutCount: 0, totalDuesCarriedForwardRs: 500, totalBatches: 1, completedBatches: 0,
    createdStudentDocIds: ["stu_next_01"], createdFeeOverrideDocIds: ["ov_next_01"],
    createdPromotionRecordIds: ["prom_01"], createdFeeStructureDocId: `feestr_${SCHOOL_1}_2027_28`,
    createdCalendarDocId: `cal_${SCHOOL_1}_2027_28`, previousCurrentSession: "2026-27",
    previousSessionsCsv: "2025-26,2026-27", appliedByUid: OWNER_UID, appliedByName: "Owner",
    appliedAtMs: now, undoExpiresAtMs: now + 86400_000, undoneByUid: "", undoneByName: "", undoneAtMs: 0,
    updatedAt: ts,
  };

  // Batch 0 from fixed Phase14Repository.applySessionStartAndPromotionBatched (includes createdAt)
  const b0 = db.batch();
  b0.set(org.collection("sessionTransitions").doc("trans_01"), baseTransition);
  b0.set(org.collection("feeStructures").doc(`feestr_${SCHOOL_1}_2027_28`), {
    schoolId: SCHOOL_1, session: "2027-28", monthOrder: ["APR", "MAY"],
    chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
    tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [],
    frozenPastCellAmountsByClass: {}, maxConcessionPercentWithoutAdminApproval: 20,
    messageTemplates: {}, updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now,
    createdAt: ts,
    updatedAt: ts,
  });
  b0.set(org.collection("schoolCalendars").doc(`cal_${SCHOOL_1}_2027_28`), {
    schoolId: SCHOOL_1, session: "2027-28", workingDays: ["MON", "TUE"],
    holidays: [], halfWorkingDays: [], workingDayExceptions: [],
    term1StartDate: "2027-04-01", term1EndDate: "2027-09-30",
    term2StartDate: "2027-10-01", term2EndDate: "2028-03-31",
    updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
  });
  await assertSucceeds(b0.commit());

  // Chunk batch from fixed Phase14Repository.applySessionStartAndPromotionBatched (includes createdAt)
  const bChunk = db.batch();
  bChunk.set(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_next_01"), makeStudentDoc(SCHOOL_1, { session: "2027-28" }));
  bChunk.set(org.collection("studentFeeOverrides").doc("ov_next_01"), {
    schoolId: SCHOOL_1, session: "2027-28", studentId: "stu_next_01", studentName: "Aarav",
    cellOverrides: {}, remark: "Carried forward", previousSessionDueAmount: 500,
    previousSessionDueLabel: "Due from 2026-27", updatedByUid: OWNER_UID, updatedByName: "Owner",
    clientEditedAtMs: now,
    createdAt: ts,
    updatedAt: ts,
  });
  bChunk.set(org.collection("promotionRecords").doc("prom_01"), {
    schoolId: SCHOOL_1, transitionId: "trans_01", fromSession: "2026-27", toSession: "2027-28",
    oldStudentDocId: "stu_01", newStudentDocId: "stu_next_01", admNo: "ADM001", studentName: "Aarav",
    fatherName: "Rajesh", mobile: "9876543210", fromClassName: "Class 1", fromSection: "A", fromRollNo: 1,
    toClassName: "Class 2", toSection: "A", toRollNo: 1, annualPercent: 85.5, annualResultStatus: "PASS",
    decision: "PROMOTED", isAlumni: false, graceRemark: "", graceApprovedByUid: "", graceApprovedByName: "",
    carriedForwardDueRs: 500, confirmedByUid: OWNER_UID, confirmedByName: "Owner", confirmedAtMs: now, updatedAt: ts,
  });
  bChunk.set(org.collection("sessionTransitions").doc("trans_01"), { ...baseTransition, completedBatches: 1 });
  await assertSucceeds(bChunk.commit());

  await assertSucceeds(org.collection("bulkImportLogs").doc("bi_01").set({
    schoolId: SCHOOL_1, session: SESSION, fileName: "students.csv", totalRows: 10,
    addedCount: 10, updatedCount: 0, skippedCount: 0, errorCount: 0, updateMatchingEnabled: false,
    actorUid: OWNER_UID, actorName: "Owner", importedAtMs: now, createdAt: ts,
  }));
  await assertSucceeds(org.collection("backupExportLogs").doc("bk_01").set({
    scope: "ORGANISATION", schoolId: "", fileName: "backup.json", includedSalaryCsv: true,
    studentCount: 10, receiptCount: 5, actorUid: OWNER_UID, actorName: "Owner", actorRole: "OWNER",
    exportedAtMs: now, createdAt: ts,
  }));
});

test("OWNER AUDIT-07: Phase 18 — classDiaryEntries (create + Owner editing Teacher's entry + delete) + classDiaryHistory + auditLog('classDiary') + birthdays", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  // Seed a diary entry originally authored by TEACHER_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("organisations").doc(ORG_ID).collection("classDiaryEntries").doc("diary_t1").set({
      schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, className: "Class 1", section: "A",
      subjectName: "Math", classwork: "Ch 1", homework: "Ex 1", note: "", photoBase64: "",
      authorUid: TEACHER_UID, authorName: "Ramesh Teacher", lastEditedByUid: TEACHER_UID,
      lastEditedByName: "Ramesh Teacher", updatedByUid: TEACHER_UID, updatedByName: "Ramesh Teacher",
      editHistory: [], createdAtMs: now - 5000, updatedAtMs: now - 5000,
      createdAt: pastTs(10000), updatedAt: pastTs(10000),
    });
  });

  // Fixed Phase18Repository.saveDiaryEntry UPDATE batch when Owner edits Teacher's entry
  const editBatch = db.batch();
  editBatch.update(org.collection("classDiaryEntries").doc("diary_t1"), {
    classwork: "Ch 1 Revised",
    homework: "Ex 1 + 2",
    note: "Checked by Owner",
    photoBase64: "",
    lastEditedByUid: OWNER_UID,
    lastEditedByName: "School Owner",
    updatedByUid: OWNER_UID,
    updatedByName: "School Owner",
    editHistory: [{ revisionNo: 1, previousClasswork: "Ch 1", previousHomework: "Ex 1", previousNote: "", hadPhoto: false, editedByUid: OWNER_UID, editedByName: "School Owner", editedAtMs: now, action: "EDITED" }],
    updatedAtMs: now,
    updatedAt: ts,
  });
  editBatch.set(org.collection("classDiaryHistory").doc("dh_01"), {
    schoolId: SCHOOL_1, session: SESSION, entryId: "diary_t1", dateIso: TODAY_ISO,
    className: "Class 1", section: "A", subjectName: "Math", action: "EDITED",
    classwork: "Ch 1 Revised", homework: "Ex 1 + 2", note: "Checked by Owner",
    previousClasswork: "", previousHomework: "", previousNote: "",
    classworkSnapshot: "Ch 1 Revised", homeworkSnapshot: "Ex 1 + 2", noteSnapshot: "Checked by Owner",
    authorUid: TEACHER_UID, authorName: "Ramesh Teacher",
    actorUid: OWNER_UID, actorName: "School Owner", timestampMs: now, createdAt: ts,
  });
  await assertSucceeds(editBatch.commit());

  // Phase 18 auditLog targetType='classDiary'
  await assertSucceeds(org.collection("auditLog").doc("log_p18_diary").set(makeAuditDoc(OWNER_UID, "classDiary", "diary_t1", "Edited diary", SCHOOL_1)));

  // Birthday config + wish create/update/delete
  await assertSucceeds(org.collection("schoolBirthdayConfigs").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, birthdayWishesEnabled: true, wishTemplateEn: "Happy Birthday!",
    wishTemplateHi: "जन्मदिन मुबारक!", excludedStudentKeys: [], excludedTeacherIds: [],
    staffDobByTeacherId: {}, updatedByUid: OWNER_UID, updatedByName: "Owner",
    updatedAtMs: now, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("birthdayWishes").doc("bw_01").set({
    schoolId: SCHOOL_1, personType: "STUDENT", personId: "stu_01", personName: "Aarav",
    className: "Class 1", section: "A", celebrationDateIso: TODAY_ISO, celebrationYear: 2026,
    wishedByUid: OWNER_UID, wishedByName: "Owner", wishedAtMs: now, channel: "WHATSAPP",
    createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("birthdayWishes").doc("bw_01").delete());
});

test("OWNER AUDIT-08: Phase 19 — studentRemarks, studentRemarkCategories, parentMeetings (create + update), studentAuthorizedPickups (create + update), gatePasses, visitorEntries + auditLog targetTypes", async () => {
  const db = dbFor(OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  await assertSucceeds(org.collection("studentRemarks").doc("rem_01").set({
    schoolId: SCHOOL_1, session: SESSION, studentId: "stu_01", studentAdmNo: "ADM001",
    studentName: "Aarav", className: "Class 1", section: "A", rollNo: 1, dateIso: TODAY_ISO,
    category: "Discipline", note: "Needs attention in class", followUpDateIso: "",
    followUpCompleted: false, followUpCompletedNote: "", status: "ACTIVE",
    cancelledReason: "", cancelledByUid: "", cancelledByName: "", cancelledAtMs: 0,
    authorUid: OWNER_UID, authorName: "Owner", createdAtMs: now, updatedAtMs: now,
    createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("studentRemarks").doc("rem_01").update({
    followUpCompleted: true, followUpCompletedNote: "Talked to parent", updatedAtMs: now + 1000, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("studentRemarkCategories").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, categories: ["Discipline", "Academic"], hideSummaryPdfFromNonAdmins: false,
    updatedByUid: OWNER_UID, updatedByName: "Owner", updatedAtMs: now, updatedAt: ts,
  }));

  // parentMeetings create + update via ref.set(payload) (exact Phase19Repository.saveParentMeeting)
  const ptmPayload = {
    schoolId: SCHOOL_1, session: SESSION, title: "PTM 1", dateIso: TODAY_ISO, timeLabel: "10:00 AM",
    className: "Class 1", section: "A", agenda: "Progress", entries: [],
    createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now, updatedAtMs: now,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(org.collection("parentMeetings").doc("ptm_01").set(ptmPayload));
  await assertSucceeds(org.collection("parentMeetings").doc("ptm_01").set({ ...ptmPayload, title: "PTM 1 Updated", updatedAtMs: now + 1000 }));

  // studentAuthorizedPickups create + update via ref.set(payload)
  const pickupPayload = {
    schoolId: SCHOOL_1, studentId: "stu_01", studentAdmNo: "ADM001", studentName: "Aarav",
    className: "Class 1", section: "A", personName: "Rajesh Sharma", relation: "Father",
    mobile: "9876543210", photoBase64: "", updatedByUid: OWNER_UID, updatedByName: "Owner",
    updatedAtMs: now, createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(org.collection("studentAuthorizedPickups").doc("pkp_01").set(pickupPayload));
  await assertSucceeds(org.collection("studentAuthorizedPickups").doc("pkp_01").set({ ...pickupPayload, relation: "Father (Verified)", updatedAtMs: now + 1000 }));

  // gatePasses + visitorEntries
  await assertSucceeds(org.collection("gatePasses").doc("gp_01").set({
    passNumber: "GP-0001", schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, leaveTime: "11:30 AM",
    studentId: "stu_01", studentAdmNo: "ADM001", studentName: "Aarav", className: "Class 1", section: "A",
    rollNo: 1, reason: "Doctor appointment", pickupPersonId: "pkp_01", pickupPersonName: "Rajesh Sharma",
    pickupRelation: "Father", pickupMobile: "9876543210", isOneTimePickup: false, oneTimeNote: "",
    guardianPhoneConfirmed: true, approvedByUid: OWNER_UID, approvedByName: "Owner",
    markedHalfDayAttendance: false, attendanceNote: "", createdByUid: OWNER_UID, createdByName: "Owner",
    createdAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  const visPayload = {
    schoolId: SCHOOL_1, dateIso: TODAY_ISO, visitorName: "Suresh", mobile: "9876543210",
    purpose: "Admission inquiry", whomToMeet: "Principal", timeIn: "10:00 AM", timeOut: "",
    status: "IN", photoBase64: "", recordedByUid: OWNER_UID, recordedByName: "Owner",
    signedOutByUid: "", signedOutByName: "", createdAtMs: now, updatedAtMs: now,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(org.collection("visitorEntries").doc("vis_01").set(visPayload));
  await assertSucceeds(org.collection("visitorEntries").doc("vis_01").set({
    ...visPayload, status: "OUT", timeOut: "10:45 AM", signedOutByUid: OWNER_UID, signedOutByName: "Owner", updatedAtMs: now + 1000,
  }));

  // Phase 19 auditLog targetTypes
  await assertSucceeds(org.collection("auditLog").doc("log_p19_rem").set(makeAuditDoc(OWNER_UID, "studentRemark", "rem_01", "Added remark", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p19_ptm").set(makeAuditDoc(OWNER_UID, "parentMeeting", "ptm_01", "Saved PTM", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p19_pkp").set(makeAuditDoc(OWNER_UID, "studentAuthorizedPickup", "pkp_01", "Saved pickup", SCHOOL_1)));
  await assertSucceeds(org.collection("auditLog").doc("log_p19_gp").set(makeAuditDoc(OWNER_UID, "gatePass", "gp_01", "Issued gate pass", SCHOOL_1)));
});

test("OWNER AUDIT-09: Legacy OWNER (8-key permissions map in members/{ownerUid}) has FULL access to J1, S1, and all modules", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const org = ctx.firestore().collection("organisations").doc(ORG_ID);
    await org.collection("members").doc(LEGACY_OWNER_UID).set(
      makeMemberDoc(LEGACY_OWNER_UID, "OWNER", legacyOwnerPerms8(), { allSchools: false, schools: [] })
    );
  });
  const db = dbFor(LEGACY_OWNER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();

  // Can upload signature + auditLog
  const bSig = db.batch();
  bSig.set(org.collection("schoolSignatures").doc("sig_legacy_owner_01"), {
    schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "School Seal", teacherId: "",
    imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
    active: true, createdBy: LEGACY_OWNER_UID, createdAt: ts,
  });
  bSig.set(org.collection("auditLog").doc("audit_legacy_sig"), {
    actorUid: LEGACY_OWNER_UID, actorName: "Legacy Owner", action: "SIGNATURE_UPLOADED",
    targetType: "schoolSignature", targetId: "sig_legacy_owner_01", summary: "Uploaded seal",
    schoolId: SCHOOL_1, createdAt: ts,
  });
  await assertSucceeds(bSig.commit());

  // Can create savedRole with salary permission
  await assertSucceeds(org.collection("savedRoles").doc("role_legacy_01").set({
    name: "Payroll Officer", permissions: perms({ salary: "edit" }),
    createdByUid: LEGACY_OWNER_UID, updatedByUid: LEGACY_OWNER_UID, createdAt: ts, updatedAt: ts,
  }));

  // Can approve join request
  const bApp = db.batch();
  bApp.set(org.collection("members").doc(PENDING_UID), makeMemberDoc(PENDING_UID, "TEACHER", perms({ marks: "edit" }), {
    lastActiveAt: ts, createdAt: ts, updatedAt: ts,
  }));
  bApp.update(org.collection("joinRequests").doc(PENDING_UID), {
    status: "approved", reviewedByUid: LEGACY_OWNER_UID, rejectionReason: "", updatedAt: ts,
  });
  await assertSucceeds(bApp.commit());
});

// =============================================================================
// PART D: 7-ACTOR SECURITY REGRESSION MATRIX (PROVING NOTHING ELSE OPENED UP)
// =============================================================================
async function seedSensitiveDocsForRegression() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const org = ctx.firestore().collection("organisations").doc(ORG_ID);
    const now = Date.now();
    await org.collection("savedRoles").doc("role_seed").set({
      name: "Clerk", permissions: perms({ fees: "edit" }),
      createdByUid: OWNER_UID, updatedByUid: OWNER_UID, createdAt: pastTs(20000), updatedAt: pastTs(20000),
    });
    await org.collection("schoolSignatures").doc("sig_seed").set({
      schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "School Seal", teacherId: "",
      imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
      active: true, createdBy: OWNER_UID, createdAt: pastTs(20000),
    });
    await org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, configJson: JSON.stringify({ version: 1 }),
      updatedBy: OWNER_UID, updatedAt: pastTs(20000),
    });
    await org.collection("auditLog").doc("aud_seed").set({
      actorUid: OWNER_UID, actorName: "Owner", action: "SEED",
      targetType: "organisation", targetId: ORG_ID, summary: "Seed audit",
      createdAt: pastTs(20000),
    });
    await org.collection("salaryMonthlyRecords").doc("sal_seed").set({
      schoolId: SCHOOL_1, yearMonth: "2026-04", staffId: "tchr_unlinked_01", staffName: "Existing",
      designation: "Teacher", staffUid: "", joiningDateIso: "2026-04-01",
      workingDaysInMonth: 26, presentDays: 26, absentDays: 0, onLeaveDays: 0, halfDays: 0, lateDays: 0,
      freeLeavesApplied: 0, unpaidAbsenceDays: 0, perDayRateRs: 500, basicSalaryRs: 15000,
      allowances: [], totalAllowancesRs: 0, grossEarningsRs: 15000, attendanceDeductionRs: 0,
      fixedDeductions: [], totalFixedDeductionsRs: 0, advanceDeductionRs: 0, linkedAdvanceIds: [],
      manualAdjustmentRs: 0, adjustmentRemark: "", netPayableRs: 15000, status: "PENDING",
      paidDateIso: "", paymentMode: "CASH", paymentReference: "", teacherSelfViewEnabled: false,
      lastLockOverrideReason: "", updatedByUid: OWNER_UID, updatedByName: "Owner",
      clientEditedAtMs: now, updatedAt: pastTs(20000),
    });
    await org.collection("classDiaryEntries").doc("diary_seed").set({
      schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, className: "Class 1", section: "A",
      subjectName: "Math", classwork: "Ch 1", homework: "Ex 1", note: "", photoBase64: "",
      authorUid: OWNER_UID, authorName: "Owner", lastEditedByUid: OWNER_UID, lastEditedByName: "Owner",
      updatedByUid: OWNER_UID, updatedByName: "Owner", editHistory: [],
      createdAtMs: now - 5000, updatedAtMs: now - 5000, createdAt: pastTs(20000), updatedAt: pastTs(20000),
    });
    await org.collection("studentRemarks").doc("rem_seed").set({
      schoolId: SCHOOL_1, session: SESSION, studentId: "stu_01", studentAdmNo: "ADM001",
      studentName: "Aarav", className: "Class 1", section: "A", rollNo: 1, dateIso: TODAY_ISO,
      category: "Discipline", note: "Seed remark", followUpDateIso: "", followUpCompleted: false,
      followUpCompletedNote: "", status: "ACTIVE", cancelledReason: "", cancelledByUid: "",
      cancelledByName: "", cancelledAtMs: 0, authorUid: OWNER_UID, authorName: "Owner",
      createdAtMs: now, updatedAtMs: now, createdAt: pastTs(20000), updatedAt: pastTs(20000),
    });
    await org.collection("gatePasses").doc("gp_seed").set({
      passNumber: "GP-0001", schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, leaveTime: "11:00",
      studentId: "stu_01", studentAdmNo: "ADM001", studentName: "Aarav", className: "Class 1", section: "A",
      rollNo: 1, reason: "Medical", pickupPersonId: "", pickupPersonName: "Father", pickupRelation: "Father",
      pickupMobile: "9876543210", isOneTimePickup: false, oneTimeNote: "", guardianPhoneConfirmed: true,
      approvedByUid: OWNER_UID, approvedByName: "Owner", markedHalfDayAttendance: false, attendanceNote: "",
      createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: now,
      createdAt: pastTs(20000), updatedAt: pastTs(20000),
    });
    await org.collection("feeReceipts").doc("rcpt_seed").set({
      schoolId: SCHOOL_1, session: SESSION, receiptNumber: "RCP-001", deviceNodeCode: "A1",
      sequenceNo: 1, receiptDateIso: TODAY_ISO, studentId: "stu_01", studentName: "Aarav",
      studentAdmNo: "ADM001", fatherName: "Rajesh", className: "Class 1", section: "A", rollNo: 1,
      lineItems: [{ id: "l1", label: "Tuition", amount: 500 }], totalBeforeConcession: 500,
      concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT", concessionTargetLineId: "",
      concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
      concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "",
      concessionApprovedByAdminName: "", netPayableAmount: 500, amountPaid: 500, balanceDueOnReceipt: 0,
      paymentMode: "CASH", paymentNote: "", status: "ISSUED", receivedByUid: OWNER_UID, receivedByName: "Owner",
      issuedAtMs: now, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
      createdAt: pastTs(20000), updatedAt: pastTs(20000),
    });
    await org.collection("teacherScopes").doc(TEACHER_UID).set({
      uid: TEACHER_UID, teacherId: "tchr_teacher", teacherName: "Teacher",
      assignedClassSectionSubjects: [`${SCHOOL_1}|Class 1|A|Math`],
      classTeacherSections: [`${SCHOOL_1}|Class 1|A`],
      updatedByUid: OWNER_UID, updatedAt: pastTs(20000),
    });
  });
}

test("7-ACTOR REGRESSION-01: TEACHER can write own allowed modules (diary/attendance/auditLog), DENIED members/savedRoles/signatures/salary/fees", async () => {
  await seedSensitiveDocsForRegression();
  const db = dbFor(TEACHER_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  // Allowed: create own diary entry & auditLog('classDiary')
  await assertSucceeds(org.collection("classDiaryEntries").doc("diary_by_t").set({
    schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, className: "Class 1", section: "A",
    subjectName: "Math", classwork: "Ch 2", homework: "Ex 2", note: "", photoBase64: "",
    authorUid: TEACHER_UID, authorName: "Teacher", lastEditedByUid: TEACHER_UID, lastEditedByName: "Teacher",
    updatedByUid: TEACHER_UID, updatedByName: "Teacher", editHistory: [],
    createdAtMs: now, updatedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(org.collection("auditLog").doc("aud_t_diary").set(makeAuditDoc(TEACHER_UID, "classDiary", "diary_by_t", "Added diary", SCHOOL_1)));

  // Denied: J1 member approval, savedRoles, S1 signatures/printConfig, salary, fees, auditLog read
  await assertFails(org.collection("savedRoles").doc("role_t").set({
    name: "Hack", permissions: perms(), createdByUid: TEACHER_UID, updatedByUid: TEACHER_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("schoolSignatures").doc("sig_t").set({
    schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "Fake Seal", teacherId: "",
    imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
    active: true, createdBy: TEACHER_UID, createdAt: ts,
  }));
  await assertFails(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, configJson: "{}", updatedBy: TEACHER_UID, updatedAt: ts,
  }));
  await assertFails(org.collection("members").doc(PENDING_UID).set(makeMemberDoc(PENDING_UID, "TEACHER", perms(), {
    lastActiveAt: ts, createdAt: ts, updatedAt: ts,
  })));
  await assertFails(org.collection("salaryMonthlyRecords").doc("sal_seed").get());
  await assertFails(org.collection("feeReceipts").doc("rcpt_seed").get());
  await assertFails(org.collection("auditLog").doc("aud_seed").get());
});

test("7-ACTOR REGRESSION-02: FEE CLERK can write fees/cashBook, DENIED members/savedRoles/signatures/salary/marks", async () => {
  await seedSensitiveDocsForRegression();
  const db = dbFor(FEE_CLERK_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  // Allowed: read feeReceipts and create a receipt
  await assertSucceeds(org.collection("feeReceipts").doc("rcpt_seed").get());
  await assertSucceeds(org.collection("feeReceipts").doc("rcpt_fc_01").set({
    schoolId: SCHOOL_1, session: SESSION, receiptNumber: "RCP-002", deviceNodeCode: "F1",
    sequenceNo: 2, receiptDateIso: TODAY_ISO, studentId: "stu_01", studentName: "Aarav",
    studentAdmNo: "ADM001", fatherName: "Rajesh", className: "Class 1", section: "A", rollNo: 1,
    lineItems: [{ id: "l1", label: "Tuition", amount: 500 }], totalBeforeConcession: 500,
    concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT", concessionTargetLineId: "",
    concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
    concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "",
    concessionApprovedByAdminName: "", netPayableAmount: 500, amountPaid: 500, balanceDueOnReceipt: 0,
    paymentMode: "CASH", paymentNote: "", status: "ISSUED", receivedByUid: FEE_CLERK_UID, receivedByName: "Fee Clerk",
    issuedAtMs: now, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
    createdAt: ts, updatedAt: ts,
  }));

  // Denied: savedRoles, signatures, salary, marks, member edits
  await assertFails(org.collection("savedRoles").doc("role_fc").set({
    name: "Clerk Role", permissions: perms(), createdByUid: FEE_CLERK_UID, updatedByUid: FEE_CLERK_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("schoolSignatures").doc("sig_fc").set({
    schoolId: SCHOOL_1, slot: "PRINCIPAL", label: "P", teacherId: "",
    imageBase64: VALID_PNG_B64, widthPx: 300, heightPx: 120, effectiveFrom: "2026-04-01",
    active: true, createdBy: FEE_CLERK_UID, createdAt: ts,
  }));
  await assertFails(org.collection("salaryMonthlyRecords").doc("sal_seed").get());
  await assertFails(org.collection("schools").doc(SCHOOL_1).collection("marks").doc("m_fc").set({
    studentId: "stu_01", schoolId: SCHOOL_1, className: "Class 1", subjectName: "Math",
    componentKey: "T1_UT", rawValue: "20", updatedByUid: FEE_CLERK_UID, updatedByName: "Fee Clerk",
    clientEditedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("members").doc(TEACHER_UID).update({ role: "ADMIN", updatedAt: ts }));
});

test("7-ACTOR REGRESSION-03: VIEW-ONLY member can read view modules, DENIED ALL writes across org", async () => {
  await seedSensitiveDocsForRegression();
  const db = dbFor(VIEW_ONLY_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();
  const now = Date.now();

  // Allowed reads
  await assertSucceeds(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_01").get());
  await assertSucceeds(org.collection("feeReceipts").doc("rcpt_seed").get());
  await assertSucceeds(org.collection("schoolSignatures").doc("sig_seed").get());
  await assertSucceeds(org.collection("savedRoles").doc("role_seed").get());

  // Denied writes everywhere
  await assertFails(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_vo").set(makeStudentDoc(SCHOOL_1)));
  await assertFails(org.collection("savedRoles").doc("role_vo").set({
    name: "View Hack", permissions: perms(), createdByUid: VIEW_ONLY_UID, updatedByUid: VIEW_ONLY_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("schoolSignatures").doc("sig_vo").set({
    schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "Seal", teacherId: "",
    imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
    active: true, createdBy: VIEW_ONLY_UID, createdAt: ts,
  }));
  await assertFails(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set({
    schoolId: SCHOOL_1, configJson: "{}", updatedBy: VIEW_ONLY_UID, updatedAt: ts,
  }));
  await assertFails(org.collection("classDiaryEntries").doc("diary_vo").set({
    schoolId: SCHOOL_1, session: SESSION, dateIso: TODAY_ISO, className: "Class 1", section: "A",
    subjectName: "Math", classwork: "X", homework: "Y", note: "", photoBase64: "",
    authorUid: VIEW_ONLY_UID, authorName: "VO", lastEditedByUid: VIEW_ONLY_UID, lastEditedByName: "VO",
    updatedByUid: VIEW_ONLY_UID, updatedByName: "VO", editHistory: [],
    createdAtMs: now, updatedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("studentRemarks").doc("rem_vo").set({
    schoolId: SCHOOL_1, session: SESSION, studentId: "stu_01", studentAdmNo: "ADM001",
    studentName: "Aarav", className: "Class 1", section: "A", rollNo: 1, dateIso: TODAY_ISO,
    category: "Discipline", note: "No write", followUpDateIso: "", followUpCompleted: false,
    followUpCompletedNote: "", status: "ACTIVE", cancelledReason: "", cancelledByUid: "",
    cancelledByName: "", cancelledAtMs: 0, authorUid: VIEW_ONLY_UID, authorName: "VO",
    createdAtMs: now, updatedAtMs: now, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("members").doc(TEACHER_UID).update({ customRoleName: "Hacked", updatedAt: ts }));
});

test("7-ACTOR REGRESSION-04: MEMBER WITH 'none' permissions CANNOT read OR write any module collection", async () => {
  await seedSensitiveDocsForRegression();
  const db = dbFor(NONE_UID);
  const org = orgRefOf(db);
  const ts = FieldValue.serverTimestamp();

  // Denied reads across all modules
  await assertFails(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_01").get());
  await assertFails(org.collection("feeReceipts").doc("rcpt_seed").get());
  await assertFails(org.collection("schoolSignatures").doc("sig_seed").get());
  await assertFails(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).get());
  await assertFails(org.collection("savedRoles").doc("role_seed").get());
  await assertFails(org.collection("classDiaryEntries").doc("diary_seed").get());
  await assertFails(org.collection("studentRemarks").doc("rem_seed").get());
  await assertFails(org.collection("gatePasses").doc("gp_seed").get());
  await assertFails(org.collection("salaryMonthlyRecords").doc("sal_seed").get());
  await assertFails(org.collection("auditLog").doc("aud_seed").get());

  // Denied writes
  await assertFails(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_none").set(makeStudentDoc(SCHOOL_1)));
  await assertFails(org.collection("savedRoles").doc("role_none").set({
    name: "None Hack", permissions: perms(), createdByUid: NONE_UID, updatedByUid: NONE_UID, createdAt: ts, updatedAt: ts,
  }));
  await assertFails(org.collection("schoolSignatures").doc("sig_none").set({
    schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "Seal", teacherId: "",
    imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
    active: true, createdBy: NONE_UID, createdAt: ts,
  }));
});

test("7-ACTOR REGRESSION-05: PENDING APPLICANT and OUTSIDER CANNOT read OR write org data", async () => {
  await seedSensitiveDocsForRegression();
  for (const uid of [PENDING_UID, OUTSIDER_UID]) {
    const db = dbFor(uid);
    const org = orgRefOf(db);
    const ts = FieldValue.serverTimestamp();

    await assertFails(org.get());
    await assertFails(org.collection("schools").doc(SCHOOL_1).get());
    await assertFails(org.collection("schools").doc(SCHOOL_1).collection("students").doc("stu_01").get());
    await assertFails(org.collection("members").get());
    await assertFails(org.collection("savedRoles").doc("role_seed").get());
    await assertFails(org.collection("schoolSignatures").doc("sig_seed").get());
    await assertFails(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).get());
    await assertFails(org.collection("feeReceipts").doc("rcpt_seed").get());
    await assertFails(org.collection("salaryMonthlyRecords").doc("sal_seed").get());
    await assertFails(org.collection("auditLog").doc("aud_seed").get());

    // Cannot write auditLog, savedRoles, signatures, or members
    await assertFails(org.collection("auditLog").doc(`aud_${uid}`).set(makeAuditDoc(uid, "classDiary", "x", "Hack")));
    await assertFails(org.collection("savedRoles").doc(`role_${uid}`).set({
      name: "Hack", permissions: perms(), createdByUid: uid, updatedByUid: uid, createdAt: ts, updatedAt: ts,
    }));
    await assertFails(org.collection("schoolSignatures").doc(`sig_${uid}`).set({
      schoolId: SCHOOL_1, slot: "SCHOOL_SEAL", label: "Seal", teacherId: "",
      imageBase64: VALID_PNG_B64, widthPx: 400, heightPx: 400, effectiveFrom: "2026-04-01",
      active: true, createdBy: uid, createdAt: ts,
    }));
    await assertFails(org.collection("members").doc(uid).set(makeMemberDoc(uid, "OWNER", ownerPerms(), {
      lastActiveAt: ts, createdAt: ts, updatedAt: ts,
    })));
  }
});

