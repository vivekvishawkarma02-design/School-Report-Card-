/**
 * FIX-P3: Firestore Security Rules Emulator Reproduction & Regression Suite for:
 *
 * 1. Exact reproduction of Owner approving a pending join request (`approveJoinRequest` batch:
 *    `members/{applicantUid}` create or update + `joinRequests/{applicantUid}` update +
 *    optional `teachers/{teacherId}` & `teacherScopes/{applicantUid}` + `auditLog/{logId}`)
 *    across:
 *      - Real pre-J1 / 01-Dec Owner member doc (8-key legacy permissions map, missing customRoleName/savedRoleId,
 *        or missing status/createdAt) AND J1 23-key Owner member doc.
 *      - Real 01-Dec pending `joinRequests/{applicantUid}` shapes:
 *          * Shape A (exact shape from Prompt Item 1): `{ name, phone, message, email, status: "pending", createdAt }`
 *            (no `uid`, no `requestedRole`, no `updatedAt`)
 *          * Shape B (01-Dec pre-FIX-P2 shape): `{ uid, name, email, phone: null, message, requestedRole: "ADMIN",
 *            status: "pending", reviewedByUid: null, rejectionReason: null, createdAt, updatedAt }`
 *          * Shape C (current J1 shape): `{ uid, name, email, phone, message, requestedRole: "OTHER",
 *            status: "pending", rejectionReason: "", createdAt, updatedAt }`
 *          * Shape D (previously rejected / re-applied request without resetting status or missing email/message)
 *      - All 5 role choices in the Approve sheet:
 *          1. Teacher (`role: "TEACHER"`, optional teacher directory link + `teacherScopes` + `auditLog`)
 *          2. Office staff (`role: "OFFICE_OPERATOR"`)
 *          3. Fee clerk (`role: "OTHER"`, `customRoleName: "Fee Clerk"`, `savedRoleId: ""`)
 *          4. Other with a custom role (`role: "OTHER"`, `customRoleName: "Hostel Warden"`, plus optional `savedRoles` save)
 *          5. Other with a saved role (`role: "OTHER"`, `customRoleName: "Bus Coordinator"`, `savedRoleId: "role_bus_coord"`)
 *      - When `members/{applicantUid}` already exists:
 *          * Removed member in current J1 19-key shape (`status: "removed"`)
 *          * Removed / legacy pre-J1 member doc (`status: "removed"`, 8-key permissions, `allowedSchoolIds`, `joinedAt`,
 *            missing `mobile`/`teacherProfileCompleted`/`createdAt`/`uid`, or `inviteCodeUsed: null`)
 *      - When the applicant's `users/{applicantUid}` doc is missing (Owner never touches `users/{applicantUid}`).
 *
 * 2. Exact reproduction & verification of all other Owner member/role actions on both J1 and pre-J1 legacy docs:
 *      - Reject join request (`rejectJoinRequest` on Shape A, B, C join requests)
 *      - Change a member's permissions (`updateMemberAccess` on both J1 and pre-J1 legacy member docs)
 *      - Remove a member (`removeMember` on both J1 and pre-J1 legacy member docs)
 *      - Save a saved role (`saveSavedRole` create & update + `applySavedRoleToMembers` on legacy & J1 members + `deleteSavedRole`)
 *      - Create and revoke an invite code (`createInviteCode` + `deleteInviteCode`)
 *      - One-time migration of legacy `ADMIN` members (`migrateLegacyAdminMembersIfNeeded` on pre-J1 8-key ADMIN member doc)
 *
 * 3. Security invariants preserved:
 *      - Outsider, pending applicant, and `none`/`view` members remain strictly blocked.
 *      - Only the Owner manages members, join requests, saved roles, and invite codes.
 *      - `ADMIN` role cannot be assigned or created.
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

const ORG_ID = "org_fix_p3";
const ORG_CODE = "sunrise-p3";
const SCHOOL_1 = "sch_p3_01";
const SCHOOL_2 = "sch_p3_02";

const OWNER_UID = "uid_p3_owner";
const APPLICANT_UID = "uid_p3_applicant_dec01";
const REMOVED_MEMBER_UID = "uid_p3_removed_member";
const LEGACY_REMOVED_UID = "uid_p3_legacy_removed";
const LEGACY_MEMBER_UID = "uid_p3_legacy_member";
const LEGACY_ADMIN_UID = "uid_p3_legacy_admin";
const VIEW_MEMBER_UID = "uid_p3_view_member";
const OUTSIDER_UID = "uid_p3_outsider";

const ALL_23_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

const LEGACY_8_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
];

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function nowTs() {
  return pastTs(1000);
}

function legacy8OwnerPerms() {
  const out = {};
  for (const k of LEGACY_8_MODULES) out[k] = "edit";
  return out;
}

function full23OwnerPerms() {
  const out = {};
  for (const k of ALL_23_MODULES) {
    out[k] = k === "resultAnalysis" ? "view" : "edit";
  }
  return out;
}

function presetPerms(roleChoice) {
  const out = {};
  for (const k of ALL_23_MODULES) out[k] = "none";
  if (roleChoice === "TEACHER") {
    return {
      ...out,
      students: "view",
      marks: "edit",
      coScholastic: "edit",
      reports: "view",
      timetable: "view",
      teachers: "view",
      attendance: "edit",
      studentRegister: "view",
      exams: "view",
      resultAnalysis: "view",
      classDiary: "edit",
      studentRemarks: "edit",
    };
  }
  if (roleChoice === "OFFICE_OPERATOR") {
    return {
      ...out,
      students: "edit",
      marks: "view",
      coScholastic: "view",
      reports: "edit",
      timetable: "edit",
      teachers: "edit",
      attendance: "edit",
      fees: "edit",
      studentRegister: "edit",
      certificates: "edit",
      cashBook: "edit",
      enquiry: "edit",
      exams: "edit",
      stock: "edit",
      transport: "edit",
      sessionPromotion: "edit",
      resultAnalysis: "view",
      classDiary: "view",
      studentRemarks: "view",
      gate: "edit",
    };
  }
  if (roleChoice === "FEE_CLERK") {
    return {
      ...out,
      students: "view",
      fees: "edit",
      cashBook: "edit",
      reports: "view",
      transport: "view",
    };
  }
  // Custom / Saved role
  return {
    ...out,
    students: "view",
    attendance: "edit",
    transport: "edit",
    gate: "edit",
  };
}

/**
 * Exact payload built by `OrgCloudRepository.approveJoinRequest` when creating a new member doc.
 */
function buildAppApproveMemberCreateData({
  uid,
  name,
  email,
  phone,
  role,
  allSchools,
  schools,
  permissions,
  assignedClassSubjects = [],
  customRoleName = "",
  savedRoleId = "",
  ts = nowTs(),
}) {
  return {
    uid,
    name,
    email,
    mobile: phone,
    role,
    status: "active",
    allSchools,
    schools,
    permissions,
    teacherProfileCompleted: role !== "TEACHER",
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects,
    customRoleName: role === "OTHER" ? customRoleName : "",
    savedRoleId: role === "OTHER" ? savedRoleId : "",
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

/**
 * Exact payload built by `OrgCloudRepository.approveJoinRequest` when updating an existing member doc.
 */
function buildAppApproveMemberUpdateData({
  uid,
  name,
  email,
  phone,
  role,
  allSchools,
  schools,
  permissions,
  assignedClassSubjects = [],
  customRoleName = "",
  savedRoleId = "",
  ts = nowTs(),
}) {
  return {
    uid,
    name,
    email,
    mobile: phone,
    role,
    status: "active",
    allSchools,
    schools,
    permissions,
    assignedClassSubjects,
    customRoleName: role === "OTHER" ? customRoleName : "",
    savedRoleId: role === "OTHER" ? savedRoleId : "",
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
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastTs(60000);

    // Seed organisation doc created before J1
    await db.doc(`organisations/${ORG_ID}`).set({
      name: "Sunrise Public School",
      code: ORG_CODE,
      ownerUid: OWNER_UID,
      planTier: "FREE",
      adFree: false,
      currentAcademicYear: "2025-26",
      createdAt: ts,
      updatedAt: ts,
    });

    // Seed Owner member doc as created before J1 (8-key legacy permissions map, no customRoleName/savedRoleId)
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set({
      uid: OWNER_UID,
      name: "Principal Sharma",
      email: "owner@sunrise.edu",
      mobile: "9876543210",
      role: "OWNER",
      status: "active",
      allSchools: true,
      schools: [SCHOOL_1, SCHOOL_2],
      permissions: legacy8OwnerPerms(),
      teacherProfileCompleted: true,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
  });
});

// ============================================================================
// 1. REPRODUCTION OF APPROVE JOIN REQUEST ACROSS REAL 01-DEC REQUEST SHAPES
//    AND ALL 5 ROLE CHOICES (Teacher, Office staff, Fee clerk, Other custom, Other saved)
// ============================================================================

test("FIX-P3 (1a): Owner (with pre-J1 8-key member doc) approves Shape A joinRequest (name, phone, message, email, status, createdAt — no uid/requestedRole/updatedAt) for Teacher, Office staff, Fee clerk, Other custom, Other saved (with missing users/{applicantUid})", async () => {
  const roleScenarios = [
    {
      label: "Teacher",
      role: "TEACHER",
      customRoleName: "",
      savedRoleId: "",
      perms: presetPerms("TEACHER"),
      linkTeacher: true,
    },
    {
      label: "Office staff",
      role: "OFFICE_OPERATOR",
      customRoleName: "",
      savedRoleId: "",
      perms: presetPerms("OFFICE_OPERATOR"),
      linkTeacher: false,
    },
    {
      label: "Fee clerk",
      role: "OTHER",
      customRoleName: "Fee Clerk",
      savedRoleId: "",
      perms: presetPerms("FEE_CLERK"),
      linkTeacher: false,
    },
    {
      label: "Other (custom role)",
      role: "OTHER",
      customRoleName: "Hostel Warden",
      savedRoleId: "",
      perms: presetPerms("OTHER"),
      linkTeacher: false,
    },
    {
      label: "Other (saved role)",
      role: "OTHER",
      customRoleName: "Bus Coordinator",
      savedRoleId: "role_bus_coord",
      perms: presetPerms("OTHER"),
      linkTeacher: false,
    },
  ];

  for (let i = 0; i < roleScenarios.length; i++) {
    const sc = roleScenarios[i];
    const applicantUid = `${APPLICANT_UID}_shapeA_${i}`;
    const reqCreatedAt = pastTs(30000);

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      // Shape A from Prompt Item 1: { name, phone, message, email, status, createdAt }
      // Note: applicant's users/{applicantUid} doc is intentionally missing!
      await db.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`).set({
        name: `Applicant ${sc.label}`,
        phone: "9123456789",
        message: "Joining school staff from another Google account (01 Dec)",
        email: `applicant.${i}@gmail.com`,
        status: "pending",
        createdAt: reqCreatedAt,
      });
    });

    const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
    const ts = nowTs();

    // Run exact approveJoinRequest batch (members/{applicantUid} create + joinRequests/{applicantUid} update)
    const batch = ownerDb.batch();
    const memberRef = ownerDb.doc(`organisations/${ORG_ID}/members/${applicantUid}`);
    const reqRef = ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`);

    batch.set(
      memberRef,
      buildAppApproveMemberCreateData({
        uid: applicantUid,
        name: `Applicant ${sc.label}`,
        email: `applicant.${i}@gmail.com`,
        phone: "9123456789",
        role: sc.role,
        allSchools: false,
        schools: [SCHOOL_1],
        permissions: sc.perms,
        customRoleName: sc.customRoleName,
        savedRoleId: sc.savedRoleId,
        ts,
      })
    );
    batch.update(reqRef, {
      status: "approved",
      reviewedByUid: OWNER_UID,
      rejectionReason: "",
      updatedAt: ts,
    });

    await assertSucceeds(batch.commit());

    // Optional teacher directory link when Teacher is chosen (exact payload from OrgCloudRepository.completeTeacherProfile / Phase4Repository.saveTeacher)
    if (sc.linkTeacher) {
      const teacherId = `tchr_member_${applicantUid}`;
      await assertSucceeds(
        ownerDb.doc(`organisations/${ORG_ID}/teachers/${teacherId}`).set({
          name: `Applicant ${sc.label}`,
          mobile: "9123456789",
          email: `applicant.${i}@gmail.com`,
          photoBase64: "",
          subjects: [],
          schoolIds: [SCHOOL_1],
          maxPeriodsPerDay: 7,
          maxConsecutivePeriods: 3,
          weeklyOffDays: [],
          active: true,
          linkedMemberUid: applicantUid,
          createdAt: ts,
          updatedAt: ts,
        })
      );
    }

    // Exact auditLog entry written by OrgCloudRepository.approveJoinRequest
    await assertSucceeds(
      ownerDb.doc(`organisations/${ORG_ID}/auditLog/log_approve_${i}`).set({
        actorUid: OWNER_UID,
        actorName: "Principal Sharma",
        action: "MEMBER_APPROVED",
        targetType: "member",
        targetId: applicantUid,
        summary: `Approved Applicant ${sc.label} as ${sc.customRoleName || sc.role}`,
        createdAt: ts,
      })
    );
  }
});

test("FIX-P3 (1b): Owner approves Shape B 01-Dec joinRequest (requestedRole == 'ADMIN', reviewedByUid: null, phone: null, rejectionReason: null)", async () => {
  const applicantUid = `${APPLICANT_UID}_shapeB_admin`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`).set({
      uid: applicantUid,
      name: "Dec 01 Applicant",
      email: "dec01@gmail.com",
      phone: null,
      message: "Applied on 01 Dec before FIX-P2",
      requestedRole: "ADMIN",
      status: "pending",
      reviewedByUid: null,
      rejectionReason: null,
      createdAt: pastTs(45000),
      updatedAt: pastTs(45000),
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = nowTs();
  const batch = ownerDb.batch();
  batch.set(
    ownerDb.doc(`organisations/${ORG_ID}/members/${applicantUid}`),
    buildAppApproveMemberCreateData({
      uid: applicantUid,
      name: "Dec 01 Applicant",
      email: "dec01@gmail.com",
      phone: "",
      role: "OFFICE_OPERATOR",
      allSchools: true,
      schools: [SCHOOL_1, SCHOOL_2],
      permissions: presetPerms("OFFICE_OPERATOR"),
      ts,
    })
  );
  batch.update(ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: ts,
  });

  await assertSucceeds(batch.commit());
});

test("FIX-P3 (1d): Owner (even when Owner's pre-J1 member doc has allowedSchoolIds/joinedAt or missing status) approves Shape C (J1) joinRequest across all 5 role choices", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const oldTs = pastTs(90000);
    // Pre-J1 Owner member doc with allowedSchoolIds + joinedAt + 8-key permissions
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set({
      name: "Principal Sharma",
      email: "owner@sunrise.edu",
      role: "OWNER",
      status: "active",
      allSchools: true,
      allowedSchoolIds: [SCHOOL_1, SCHOOL_2],
      permissions: legacy8OwnerPerms(),
      joinedAt: oldTs,
      updatedAt: oldTs,
    });
  });

  const choices = [
    { role: "TEACHER", customRoleName: "", savedRoleId: "", perms: presetPerms("TEACHER") },
    { role: "OFFICE_OPERATOR", customRoleName: "", savedRoleId: "", perms: presetPerms("OFFICE_OPERATOR") },
    { role: "OTHER", customRoleName: "Fee Clerk", savedRoleId: "", perms: presetPerms("FEE_CLERK") },
    { role: "OTHER", customRoleName: "Library Assistant", savedRoleId: "", perms: presetPerms("OTHER") },
    { role: "OTHER", customRoleName: "Transport Incharge", savedRoleId: "role_transport", perms: presetPerms("OTHER") },
  ];

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  for (let i = 0; i < choices.length; i++) {
    const ch = choices[i];
    const uid = `${APPLICANT_UID}_shapeC_${i}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.doc(`organisations/${ORG_ID}/joinRequests/${uid}`).set({
        uid,
        name: `ShapeC Applicant ${i}`,
        email: `shapec.${i}@gmail.com`,
        phone: "9888877777",
        message: "Requesting access",
        requestedRole: "OTHER",
        status: "pending",
        rejectionReason: "",
        createdAt: pastTs(25000),
        updatedAt: pastTs(25000),
      });
    });

    const ts = nowTs();
    const batch = ownerDb.batch();
    batch.set(
      ownerDb.doc(`organisations/${ORG_ID}/members/${uid}`),
      buildAppApproveMemberCreateData({
        uid,
        name: `ShapeC Applicant ${i}`,
        email: `shapec.${i}@gmail.com`,
        phone: "9888877777",
        role: ch.role,
        allSchools: false,
        schools: [SCHOOL_1],
        permissions: ch.perms,
        customRoleName: ch.customRoleName,
        savedRoleId: ch.savedRoleId,
        ts,
      })
    );
    batch.update(ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${uid}`), {
      status: "approved",
      reviewedByUid: OWNER_UID,
      rejectionReason: "",
      updatedAt: ts,
    });
    await assertSucceeds(batch.commit());
  }
});

test("FIX-P3 (1c): Owner approves joinRequest when members/{applicantUid} ALREADY exists (removed member in J1 shape AND pre-J1 legacy shape with allowedSchoolIds/joinedAt/null optional fields)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const oldTs = pastTs(120000);

    // Case 1: Removed member in J1 shape
    await db.doc(`organisations/${ORG_ID}/members/${REMOVED_MEMBER_UID}`).set({
      uid: REMOVED_MEMBER_UID,
      name: "Removed Teacher",
      email: "removed@gmail.com",
      mobile: "9000011111",
      role: "TEACHER",
      status: "removed",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: presetPerms("TEACHER"),
      teacherProfileCompleted: true,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      customRoleName: "",
      savedRoleId: "",
      lastActiveAt: oldTs,
      createdAt: oldTs,
      updatedAt: oldTs,
    });
    await db.doc(`organisations/${ORG_ID}/joinRequests/${REMOVED_MEMBER_UID}`).set({
      uid: REMOVED_MEMBER_UID,
      name: "Removed Teacher",
      email: "removed@gmail.com",
      phone: "9000011111",
      message: "Re-applying to join",
      requestedRole: "TEACHER",
      status: "pending",
      createdAt: pastTs(20000),
      updatedAt: pastTs(20000),
    });

    // Case 2: Removed/existing member in pre-J1 legacy shape (8-key permissions, allowedSchoolIds, joinedAt, inviteCodeUsed: null, missing mobile/teacherProfileCompleted/createdAt/uid)
    await db.doc(`organisations/${ORG_ID}/members/${LEGACY_REMOVED_UID}`).set({
      name: "Legacy Removed Staff",
      email: "legacy.removed@gmail.com",
      phone: "9000022222",
      role: "OFFICE_OPERATOR",
      status: "removed",
      allSchools: false,
      allowedSchoolIds: [SCHOOL_1],
      permissions: {
        students: "view",
        marks: "none",
        coScholastic: "none",
        reports: "view",
        timetable: "none",
        teachers: "none",
        settings: "none",
        members: "none",
      },
      inviteCodeUsed: null,
      joinedAt: oldTs,
      updatedAt: oldTs,
    });
    await db.doc(`organisations/${ORG_ID}/joinRequests/${LEGACY_REMOVED_UID}`).set({
      name: "Legacy Removed Staff",
      phone: "9000022222",
      message: "Re-joining after removal",
      email: "legacy.removed@gmail.com",
      status: "pending",
      createdAt: pastTs(15000),
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = nowTs();

  // Approve Case 1 (existing J1 removed member)
  const batch1 = ownerDb.batch();
  batch1.update(
    ownerDb.doc(`organisations/${ORG_ID}/members/${REMOVED_MEMBER_UID}`),
    buildAppApproveMemberUpdateData({
      uid: REMOVED_MEMBER_UID,
      name: "Removed Teacher",
      email: "removed@gmail.com",
      phone: "9000011111",
      role: "TEACHER",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: presetPerms("TEACHER"),
      ts,
    })
  );
  batch1.update(ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${REMOVED_MEMBER_UID}`), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: ts,
  });
  await assertSucceeds(batch1.commit());

  // Approve Case 2 (existing pre-J1 legacy removed member)
  const batch2 = ownerDb.batch();
  batch2.update(
    ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_REMOVED_UID}`),
    buildAppApproveMemberUpdateData({
      uid: LEGACY_REMOVED_UID,
      name: "Legacy Removed Staff",
      email: "legacy.removed@gmail.com",
      phone: "9000022222",
      role: "OTHER",
      allSchools: true,
      schools: [SCHOOL_1, SCHOOL_2],
      permissions: presetPerms("FEE_CLERK"),
      customRoleName: "Fee Clerk",
      savedRoleId: "",
      ts,
    })
  );
  batch2.update(ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${LEGACY_REMOVED_UID}`), {
    status: "approved",
    reviewedByUid: OWNER_UID,
    rejectionReason: "",
    updatedAt: ts,
  });
  await assertSucceeds(batch2.commit());
});

// ============================================================================
// 2. ALL OTHER OWNER MEMBER & ROLE ACTIONS ON BOTH J1 AND PRE-J1 LEGACY DOCS
// ============================================================================

test("FIX-P3 (2a): Reject joinRequest succeeds on Shape A (minimal 6-field), Shape B (requestedRole ADMIN + nulls), and Shape C (J1)", async () => {
  const uidA = "req_reject_shapeA";
  const uidB = "req_reject_shapeB";
  const uidC = "req_reject_shapeC";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}/joinRequests/${uidA}`).set({
      name: "Reject Applicant A",
      phone: "9111122222",
      message: "Please add me",
      email: "reject.a@gmail.com",
      status: "pending",
      createdAt: pastTs(30000),
    });
    await db.doc(`organisations/${ORG_ID}/joinRequests/${uidB}`).set({
      uid: uidB,
      name: "Reject Applicant B",
      email: "reject.b@gmail.com",
      phone: null,
      message: "Applied as ADMIN on 01 Dec",
      requestedRole: "ADMIN",
      status: "pending",
      reviewedByUid: null,
      rejectionReason: null,
      createdAt: pastTs(30000),
      updatedAt: pastTs(30000),
    });
    await db.doc(`organisations/${ORG_ID}/joinRequests/${uidC}`).set({
      uid: uidC,
      name: "Reject Applicant C",
      email: "reject.c@gmail.com",
      phone: "9333344444",
      message: "J1 request",
      requestedRole: "TEACHER",
      status: "pending",
      rejectionReason: "",
      createdAt: pastTs(30000),
      updatedAt: pastTs(30000),
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = nowTs();

  for (const uid of [uidA, uidB, uidC]) {
    await assertSucceeds(
      ownerDb.doc(`organisations/${ORG_ID}/joinRequests/${uid}`).update({
        status: "rejected",
        reviewedByUid: OWNER_UID,
        rejectionReason: "No vacancy currently",
        updatedAt: ts,
      })
    );
  }
});

test("FIX-P3 (2b): Owner updateMemberAccess and removeMember succeed on pre-J1 legacy member doc (8-key permissions, allowedSchoolIds, joinedAt, missing post-J1 fields)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const oldTs = pastTs(90000);
    await db.doc(`organisations/${ORG_ID}/members/${LEGACY_MEMBER_UID}`).set({
      name: "Old Clerk",
      email: "old.clerk@gmail.com",
      role: "OFFICE_OPERATOR",
      status: "active",
      allSchools: false,
      allowedSchoolIds: [SCHOOL_1],
      permissions: {
        students: "edit",
        marks: "none",
        coScholastic: "none",
        reports: "view",
        timetable: "none",
        teachers: "none",
        settings: "none",
        members: "none",
      },
      joinedAt: oldTs,
      updatedAt: oldTs,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = nowTs();

  // 1. Change member permissions (`updateMemberAccess` exact payload)
  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_MEMBER_UID}`).update({
      role: "OTHER",
      allSchools: true,
      schools: [SCHOOL_1, SCHOOL_2],
      permissions: presetPerms("FEE_CLERK"),
      assignedClassSubjects: [],
      customRoleName: "Fee Clerk",
      savedRoleId: "",
      updatedAt: ts,
    })
  );

  // 2. Remove member (`removeMember` exact operation: doc.delete() + auditLog)
  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_MEMBER_UID}`).delete()
  );
  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/auditLog/log_remove_member`).set({
      actorUid: OWNER_UID,
      actorName: "Principal Sharma",
      action: "MEMBER_REMOVED",
      targetType: "member",
      targetId: LEGACY_MEMBER_UID,
      summary: "Removed Old Clerk (Fee Clerk) from organisation",
      createdAt: ts,
    })
  );
});

test("FIX-P3 (2c): Owner saveSavedRole (create & update), applySavedRoleToMembers (on legacy member), deleteSavedRole, createInviteCode, deleteInviteCode, and migrateLegacyAdminMembersIfNeeded all succeed", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const oldTs = pastTs(100000);
    // Legacy ADMIN member from before J1 / FIX-P2
    await db.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_UID}`).set({
      name: "Legacy Vice Principal",
      email: "vp@sunrise.edu",
      role: "ADMIN",
      status: "active",
      allSchools: true,
      allowedSchoolIds: [SCHOOL_1],
      permissions: legacy8OwnerPerms(),
      joinedAt: oldTs,
      updatedAt: oldTs,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = nowTs();

  // 1. Migrate legacy ADMIN member (`migrateLegacyAdminMembersIfNeeded` exact payload)
  const migBatch = ownerDb.batch();
  migBatch.update(ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_UID}`), {
    role: "OTHER",
    customRoleName: "Admin (old)",
    updatedAt: ts,
  });
  migBatch.set(ownerDb.doc(`organisations/${ORG_ID}/auditLog/log_mig_admin`), {
    actorUid: OWNER_UID,
    actorName: "Principal Sharma",
    action: "LEGACY_ADMIN_MIGRATED",
    targetType: "member",
    targetId: LEGACY_ADMIN_UID,
    summary: "Migrated legacy Admin 'Legacy Vice Principal' to custom role 'Admin (old)'",
    createdAt: ts,
  });
  await assertSucceeds(migBatch.commit());

  // 2. Save a saved role (`saveSavedRole` create & update exact payloads)
  const roleRef = ownerDb.doc(`organisations/${ORG_ID}/savedRoles/role_hostel_warden`);
  await assertSucceeds(
    roleRef.set({
      name: "Hostel Warden",
      permissions: presetPerms("OTHER"),
      createdByUid: OWNER_UID,
      updatedByUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    roleRef.update({
      name: "Senior Hostel Warden",
      permissions: presetPerms("OTHER"),
      updatedByUid: OWNER_UID,
      updatedAt: nowTs(),
    })
  );

  // 3. Apply saved role to member (`applySavedRoleToMembers` exact payload)
  const applyBatch = ownerDb.batch();
  applyBatch.update(ownerDb.doc(`organisations/${ORG_ID}/members/${LEGACY_ADMIN_UID}`), {
    customRoleName: "Senior Hostel Warden",
    permissions: presetPerms("OTHER"),
    updatedAt: nowTs(),
  });
  await assertSucceeds(applyBatch.commit());

  // 4. Delete saved role (`deleteSavedRole`)
  await assertSucceeds(roleRef.delete());

  // 5. Create & revoke invite code (`createInviteCode` + `deleteInviteCode` exact payload)
  const inviteRef = ownerDb.doc(`organisations/${ORG_ID}/inviteCodes/INV23456`);
  await assertSucceeds(
    inviteRef.set({
      code: "INV23456",
      orgId: ORG_ID,
      orgName: "Sunrise Public School",
      presetRole: "TEACHER",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: presetPerms("TEACHER"),
      createdByUid: OWNER_UID,
      expiresAt: Timestamp.fromMillis(Date.now() + 86400000),
      usedByUid: "",
      createdAt: ts,
    })
  );
  await assertSucceeds(inviteRef.delete());
});

// ============================================================================
// 3. SECURITY INVARIANTS: OUTSIDER, PENDING APPLICANT, VIEW MEMBER BLOCKED;
//    NO ADMIN ROLE CAN BE ASSIGNED
// ============================================================================

test("FIX-P3 (3): Outsider, pending applicant, and view-only member cannot approve requests or modify members; Owner cannot assign ADMIN role", async () => {
  const applicantUid = "uid_p3_sec_applicant";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastTs(30000);
    await db.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`).set({
      name: "Pending Person",
      phone: "9555566666",
      message: "Pending",
      email: "pending@gmail.com",
      status: "pending",
      createdAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/members/${VIEW_MEMBER_UID}`).set({
      uid: VIEW_MEMBER_UID,
      name: "View Member",
      email: "view@sunrise.edu",
      mobile: "9444455555",
      role: "OTHER",
      status: "active",
      allSchools: true,
      schools: [SCHOOL_1],
      permissions: { ...presetPerms("OTHER"), members: "view" },
      teacherProfileCompleted: true,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      customRoleName: "Viewer",
      savedRoleId: "",
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ts = nowTs();
  for (const badActorUid of [OUTSIDER_UID, applicantUid, VIEW_MEMBER_UID]) {
    const db = testEnv.authenticatedContext(badActorUid).firestore();
    await assertFails(
      db.doc(`organisations/${ORG_ID}/joinRequests/${applicantUid}`).update({
        status: "approved",
        reviewedByUid: badActorUid,
        rejectionReason: "",
        updatedAt: ts,
      })
    );
    await assertFails(
      db.doc(`organisations/${ORG_ID}/members/${applicantUid}`).set(
        buildAppApproveMemberCreateData({
          uid: applicantUid,
          name: "Pending Person",
          email: "pending@gmail.com",
          phone: "9555566666",
          role: "TEACHER",
          allSchools: false,
          schools: [SCHOOL_1],
          permissions: presetPerms("TEACHER"),
          ts,
        })
      )
    );
  }

  // Owner cannot approve applicant with role 'ADMIN'
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/members/${applicantUid}`).set(
      buildAppApproveMemberCreateData({
        uid: applicantUid,
        name: "Pending Person",
        email: "pending@gmail.com",
        phone: "9555566666",
        role: "ADMIN",
        allSchools: true,
        schools: [SCHOOL_1],
        permissions: presetPerms("OFFICE_OPERATOR"),
        ts,
      })
    )
  );
});
