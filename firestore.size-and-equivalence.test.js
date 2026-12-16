/**
 * Step 3 & 4: Firestore Rules Compiled Size Guard + Full Module Role-Matrix Equivalence Test.
 *
 * Verifies:
 *  1. Compiled AST size of firestore.rules (stripped of source positions) is <= 230,000 bytes
 *     (safely under the 256,000-byte Firebase live deployment limit).
 *  2. Across EVERY module collection, the exact RBAC expectations hold for all 6 actors:
 *     - OWNER
 *     - ADMIN
 *     - MEMBER_EDIT (active non-admin member assigned to SCHOOL_1 with target module = 'edit')
 *     - MEMBER_VIEW (active non-admin member assigned to SCHOOL_1 with target module = 'view')
 *     - MEMBER_NONE (active non-admin member assigned to SCHOOL_1 with all modules = 'none')
 *     - OUTSIDER (signed-in user not belonging to ORG_ID)
 *  3. Explicit coverage of:
 *     - Creating and updating a student with all extended transport fields
 *     - Saving fee structures, fee overrides, fee receipts, fee message logs, and fee audit logs
 *     - Saving, editing (with reason), and cancelling cash book entries + settings + day closings + audit logs
 *     - Creating, reading, updating, and deleting transport routes, vehicle documents, and settings
 */

const fs = require("node:fs");
const path = require("node:path");
const { execFileSync } = require("node:child_process");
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
const SKIP_SIZE_CHECK = process.env.SKIP_RULES_SIZE_CHECK === "1";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_equiv_01";
const ORG_CODE = "equiv-school-01";
const SCHOOL_1 = "sch_main_01";

const OWNER_UID = "uid_eq_owner";
const ADMIN_UID = "uid_eq_admin";
const EDIT_UID = "uid_eq_edit";
const VIEW_UID = "uid_eq_view";
const NONE_UID = "uid_eq_none";
const OUTSIDER_UID = "uid_eq_outsider";
const APP_OWNER_EMAIL = "vivekvishawkarma02@gmail.com";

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

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function memberDoc(uid, role, permissions, allSchools = false) {
  const ts = pastTs(10000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9000000000",
    role,
    status: "active",
    allSchools,
    schools: allSchools ? [] : [SCHOOL_1],
    permissions,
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
  const ts = pastTs(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`orgCodes/${ORG_CODE}`).set({
      orgId: ORG_ID,
      name: "Equivalence School",
      ownerUid: OWNER_UID,
      createdAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}`).set({
      name: "Equivalence School",
      code: ORG_CODE,
      ownerUid: OWNER_UID,
      contactMobile: "9000000001",
      contactEmail: "owner@school.test",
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
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).set({
      schoolKey: SCHOOL_1,
      name: "Main Campus",
      address: "Campus Road",
      mobile: "9000000001",
      email: "main@school.test",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(
      memberDoc(OWNER_UID, "OWNER", perms(Object.fromEntries(ALL_MODULES.map((m) => [m, m === "resultAnalysis" ? "view" : "edit"]))), true)
    );
    await db.doc(`organisations/${ORG_ID}/members/${ADMIN_UID}`).set(
      memberDoc(ADMIN_UID, "ADMIN", perms(Object.fromEntries(ALL_MODULES.map((m) => [m, m === "salary" ? "none" : m === "resultAnalysis" ? "view" : "edit"]))), false)
    );
    await db.doc(`organisations/${ORG_ID}/members/${NONE_UID}`).set(
      memberDoc(NONE_UID, "OFFICE_OPERATOR", perms(), false)
    );
    // Pre-seed a student so dependent rules (e.g. class teacher / marks / updates) have a valid target
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`).set({
      schoolId: SCHOOL_1,
      classId: "cls_5",
      session: "2026-2027",
      admNo: "ADM001",
      name: "Seed Student",
      fatherName: "Parent Name",
      motherName: "Mother Name",
      dob: "2015-01-01",
      mobile: "9000000002",
      address: "Street 1",
      photoBase64: "",
      className: "5",
      section: "A",
      rollNo: 1,
      sample: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/teachers/tchr_seed`).set({
      name: "Seed Teacher",
      mobile: "9000000003",
      email: "tchr@school.test",
      photoBase64: "",
      subjects: ["Maths"],
      schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 6,
      maxConsecutivePeriods: 3,
      weeklyOffDays: ["SUN"],
      active: true,
      linkedMemberUid: "",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc("appConfig/adsConfig").set({
      globalEnabled: true,
    });
  });
});

async function seedScopedMembers(moduleKey, extraPerms = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const editPerms = moduleKey ? perms({ [moduleKey]: "edit", ...extraPerms }) : perms(extraPerms);
    const viewPerms = moduleKey ? perms({ [moduleKey]: "view" }) : perms();
    await db.doc(`organisations/${ORG_ID}/members/${EDIT_UID}`).set(memberDoc(EDIT_UID, "OFFICE_OPERATOR", editPerms, false));
    await db.doc(`organisations/${ORG_ID}/members/${VIEW_UID}`).set(memberDoc(VIEW_UID, "OFFICE_OPERATOR", viewPerms, false));
  });
}

function actorDbs() {
  return {
    OWNER: { uid: OWNER_UID, db: testEnv.authenticatedContext(OWNER_UID, { email: `${OWNER_UID}@school.test`, email_verified: true }).firestore() },
    ADMIN: { uid: ADMIN_UID, db: testEnv.authenticatedContext(ADMIN_UID, { email: `${ADMIN_UID}@school.test`, email_verified: true }).firestore() },
    EDIT: { uid: EDIT_UID, db: testEnv.authenticatedContext(EDIT_UID, { email: `${EDIT_UID}@school.test`, email_verified: true }).firestore() },
    VIEW: { uid: VIEW_UID, db: testEnv.authenticatedContext(VIEW_UID, { email: `${VIEW_UID}@school.test`, email_verified: true }).firestore() },
    NONE: { uid: NONE_UID, db: testEnv.authenticatedContext(NONE_UID, { email: `${NONE_UID}@school.test`, email_verified: true }).firestore() },
    OUTSIDER: { uid: OUTSIDER_UID, db: testEnv.authenticatedContext(OUTSIDER_UID, { email: `${OUTSIDER_UID}@school.test`, email_verified: true }).firestore() },
  };
}

async function expectBool(promise, shouldSucceed, label) {
  if (shouldSucceed) {
    await assertSucceeds(promise).catch((e) => {
      throw new assert.AssertionError({ message: `Expected ALLOW for ${label}, got DENY: ${e.message}` });
    });
  } else {
    await assertFails(promise).catch((e) => {
      throw new assert.AssertionError({ message: `Expected DENY for ${label}, got ALLOW` });
    });
  }
}

/**
 * Verifies a full 6-actor x 4-operation matrix for any collection.
 */
async function verifyMatrix({
  name,
  moduleKey,
  extraEditPerms = {},
  docPath,
  listPath = null,
  makeCreate,
  makeUpdate,
  seedDoc,
  allowRead,   // { OWNER, ADMIN, EDIT, VIEW, NONE, OUTSIDER }
  allowCreate,
  allowUpdate,
  allowDelete,
}) {
  await seedScopedMembers(moduleKey, extraEditPerms);
  const actors = actorDbs();
  const roles = ["OWNER", "ADMIN", "EDIT", "VIEW", "NONE", "OUTSIDER"];

  // 1. Seed document for GET / LIST
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(docPath("seed")).set(seedDoc(OWNER_UID, "OWNER", "seed"));
  });

  // Check READ (get + list)
  for (const r of roles) {
    const { db } = actors[r];
    await expectBool(db.doc(docPath("seed")).get(), allowRead[r], `${name} GET [${r}]`);
    if (listPath) {
      await expectBool(db.collection(listPath).get(), allowRead[r], `${name} LIST [${r}]`);
    }
  }

  // Check CREATE (ensure target doc does not pre-exist for fixed-ID collections)
  for (const r of roles) {
    const { uid, db } = actors[r];
    const id = `cr_${r.toLowerCase()}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(docPath(id)).delete().catch(() => {});
    });
    await expectBool(db.doc(docPath(id)).set(makeCreate(uid, r, id)), allowCreate[r], `${name} CREATE [${r}]`);
  }

  // Check UPDATE (on fresh seeded doc per actor)
  for (const r of roles) {
    const { uid, db } = actors[r];
    const id = `upd_${r.toLowerCase()}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(docPath(id)).set(seedDoc(uid, r, id));
    });
    await expectBool(db.doc(docPath(id)).update(makeUpdate(uid, r, id)), allowUpdate[r], `${name} UPDATE [${r}]`);
  }

  // Check DELETE (on fresh seeded doc per actor)
  for (const r of roles) {
    const { db } = actors[r];
    const id = `del_${r.toLowerCase()}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(docPath(id)).set(seedDoc(OWNER_UID, "OWNER", id));
    });
    await expectBool(db.doc(docPath(id)).delete(), allowDelete[r], `${name} DELETE [${r}]`);
  }
}

test("0. Size Guard: compiled firestore.rules AST stays safely below 230,000 bytes", () => {
  if (SKIP_SIZE_CHECK) return;
  const out = execFileSync("node", [path.join(__dirname, "scripts/check-firestore-rules-size.mjs"), RULES_PATH, "230000"], {
    encoding: "utf8",
  });
  assert.match(out, /OK: Compiled rules AST/);
});

test("1. Core & Admin collections equivalence (users, orgCodes, organisations, members, joinRequests, inviteCodes, auditLog, deletedUsers, schools)", async () => {
  await seedScopedMembers("members");
  const actors = actorDbs();
  const ts = pastTs(3000);

  // users/{uid}: self-only get/create/update/delete, no list
  await expectBool(actors.EDIT.db.doc(`users/${EDIT_UID}`).set({ uid: EDIT_UID, name: "Edit", email: "e@t.co", memberships: [], pendingRequests: [], createdAt: ts, updatedAt: ts }), true, "users self create");
  await expectBool(actors.EDIT.db.doc(`users/${EDIT_UID}`).get(), true, "users self get");
  await expectBool(actors.OWNER.db.doc(`users/${EDIT_UID}`).get(), false, "users other get");
  await expectBool(actors.OWNER.db.collection("users").get(), false, "users list");

  // organisations/{orgId}: active member get; owner/admin/settings update (no subscription touch); owner-only delete; no list
  for (const r of ["OWNER", "ADMIN", "EDIT", "VIEW", "NONE"]) {
    await expectBool(actors[r].db.doc(`organisations/${ORG_ID}`).get(), true, `org get [${r}]`);
  }
  await expectBool(actors.OUTSIDER.db.doc(`organisations/${ORG_ID}`).get(), false, "org get [OUTSIDER]");
  await expectBool(actors.OWNER.db.collection("organisations").get(), false, "org list");
  await expectBool(actors.OWNER.db.doc(`organisations/${ORG_ID}`).update({ name: "Renamed", updatedAt: ts }), true, "org update [OWNER]");
  await expectBool(actors.ADMIN.db.doc(`organisations/${ORG_ID}`).update({ name: "Renamed2", updatedAt: ts }), true, "org update [ADMIN]");
  await expectBool(actors.VIEW.db.doc(`organisations/${ORG_ID}`).update({ name: "Nope", updatedAt: ts }), false, "org update [VIEW]");
  await expectBool(actors.ADMIN.db.doc(`organisations/${ORG_ID}`).delete(), false, "org delete [ADMIN]");

  // members/{memberUid}: members perm + role matrix (create non-owner by OWNER/members:edit; edit perm; OWNER/self delete)
  for (const [r, canRead, canCreate, canUpdate, canDelete] of [
    ["OWNER", true, true, true, true],
    ["ADMIN", true, true, true, false],
    ["EDIT", true, true, true, false],
    ["VIEW", true, false, false, false],
    ["NONE", false, false, false, false],
    ["OUTSIDER", false, false, false, false],
  ]) {
    await expectBool(actors[r].db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).get(), canRead, `members GET other [${r}]`);
    const cid = `mem_new_${r.toLowerCase()}`;
    await expectBool(actors[r].db.doc(`organisations/${ORG_ID}/members/${cid}`).set(memberDoc(cid, "OFFICE_OPERATOR", perms(), false)), canCreate, `members CREATE [${r}]`);
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(`organisations/${ORG_ID}/members/m_upd_${r.toLowerCase()}`).set(memberDoc(`m_upd_${r.toLowerCase()}`, "TEACHER", perms(), false));
    });
    await expectBool(actors[r].db.doc(`organisations/${ORG_ID}/members/m_upd_${r.toLowerCase()}`).update({ status: "removed", updatedAt: ts }), canUpdate, `members UPDATE [${r}]`);
    await expectBool(actors[r].db.doc(`organisations/${ORG_ID}/members/m_upd_${r.toLowerCase()}`).delete(), canDelete, `members DELETE [${r}]`);
  }
  await expectBool(actors.NONE.db.doc(`organisations/${ORG_ID}/members/${NONE_UID}`).get(), true, "members self GET [NONE]");

  // joinRequests
  await expectBool(actors.OUTSIDER.db.doc(`organisations/${ORG_ID}/joinRequests/${OUTSIDER_UID}`).set({ uid: OUTSIDER_UID, name: "Out", email: "o@t.co", message: "Hi", requestedRole: "TEACHER", status: "pending", createdAt: ts, updatedAt: ts }), true, "joinReq outsider create");
  await expectBool(actors.EDIT.db.doc(`organisations/${ORG_ID}/joinRequests/${OUTSIDER_UID}`).update({ status: "approved", reviewedByUid: EDIT_UID, updatedAt: ts }), true, "joinReq edit approve");
  await expectBool(actors.VIEW.db.doc(`organisations/${ORG_ID}/joinRequests/${OUTSIDER_UID}`).get(), true, "joinReq view read");
  await expectBool(actors.NONE.db.doc(`organisations/${ORG_ID}/joinRequests/${OUTSIDER_UID}`).get(), false, "joinReq none read");

  // inviteCodes (OWNER-only create/delete)
  const invPayload = (uid) => ({ code: "INV1234", orgId: ORG_ID, orgName: "Equiv School", presetRole: "TEACHER", allSchools: false, schools: [SCHOOL_1], permissions: perms(), createdByUid: uid, expiresAt: pastTs(-3600000), usedByUid: "", createdAt: ts });
  await expectBool(actors.OWNER.db.doc(`organisations/${ORG_ID}/inviteCodes/INV1234`).set(invPayload(OWNER_UID)), true, "inviteCodes OWNER create");
  await expectBool(actors.ADMIN.db.doc(`organisations/${ORG_ID}/inviteCodes/INV8888`).set(invPayload(ADMIN_UID)), false, "inviteCodes legacy ADMIN create deny");
  await expectBool(actors.EDIT.db.doc(`organisations/${ORG_ID}/inviteCodes/INV9999`).set(invPayload(EDIT_UID)), false, "inviteCodes non-owner create deny");
  await expectBool(actors.VIEW.db.collection(`organisations/${ORG_ID}/inviteCodes`).get(), true, "inviteCodes VIEW list");
  await expectBool(actors.NONE.db.collection(`organisations/${ORG_ID}/inviteCodes`).get(), false, "inviteCodes NONE list");

  // auditLog & deletedUsers (OWNER-only read)
  await expectBool(actors.ADMIN.db.doc(`organisations/${ORG_ID}/auditLog/al_1`).set({ actorUid: ADMIN_UID, actorName: "Admin", action: "TEST", targetType: "student", targetId: "s1", summary: "OK", createdAt: ts }), true, "auditLog create");
  await expectBool(actors.NONE.db.collection(`organisations/${ORG_ID}/auditLog`).get(), false, "auditLog list NONE deny");
  await expectBool(actors.ADMIN.db.collection(`organisations/${ORG_ID}/auditLog`).get(), false, "auditLog list legacy ADMIN deny");
  await expectBool(actors.OWNER.db.collection(`organisations/${ORG_ID}/auditLog`).get(), true, "auditLog list OWNER");
  await expectBool(actors.OWNER.db.doc(`organisations/${ORG_ID}/auditLog/al_1`).delete(), false, "auditLog delete denied outside teardown");
  await expectBool(actors.NONE.db.doc(`organisations/${ORG_ID}/deletedUsers/${NONE_UID}`).set({ uid: NONE_UID, deletedAt: ts }), true, "deletedUsers self create");
  await expectBool(actors.NONE.db.doc(`organisations/${ORG_ID}/deletedUsers/${NONE_UID}`).delete(), false, "deletedUsers delete denied");

  // schools (settings edit; OWNER-only delete)
  await seedScopedMembers("settings");
  const schDoc = { schoolKey: "sch_02", name: "Branch 2", address: "Addr", mobile: "90000", email: "b@s.co", logoBase64: "", active: true, classGroups: [], classes: [], createdAt: ts, updatedAt: ts };
  await expectBool(actors.EDIT.db.doc(`organisations/${ORG_ID}/schools/sch_02`).set(schDoc), true, "schools settings:edit create");
  await expectBool(actors.VIEW.db.doc(`organisations/${ORG_ID}/schools/sch_02`).update({ name: "X", updatedAt: ts }), false, "schools settings:view update deny");
  await expectBool(actors.ADMIN.db.doc(`organisations/${ORG_ID}/schools/sch_02`).delete(), false, "schools legacy ADMIN delete deny");
  await expectBool(actors.OWNER.db.doc(`organisations/${ORG_ID}/schools/sch_02`).delete(), true, "schools OWNER delete");
});

test("2. Students (including extended transport fields), Marks, MarkEditLogs, CoScholastic & TermInfo equivalence", async () => {
  const ts = pastTs(3000);
  const fullStudent = () => ({
    schoolId: SCHOOL_1, classId: "cls_5", session: "2026-2027", admNo: "ADM900", name: "Kavya Verma",
    fatherName: "Suresh Verma", motherName: "Meena Verma", dob: "2016-05-12", mobile: "9876543210",
    secondMobile: "9876543211", address: "Lane 4", photoBase64: "", className: "5", section: "A", rollNo: 12,
    admissionDate: "2024-04-01", previousSchool: "Primary Academy", siblingGroupId: "sib_1",
    usesTransport: true, transportRouteId: "route_north", transportRouteName: "North Line",
    transportStopId: "stop_2", transportStopName: "Main Chowk", transportTripType: "PICKUP_ONLY",
    transportMonthlyAmount: 950, transportStartMonth: "APR", transportEndMonth: "MAR",
    transportFeeOverridden: true, transportOverrideRemark: "Sibling half concession",
    transportPriorMonthlyAmount: 1100, transportFeeEffectiveFromMonth: "JUL",
    status: "ACTIVE", leftDate: "", leftReason: "", sample: false, createdAt: ts, updatedAt: ts,
  });

  await verifyMatrix({
    name: "students (with all transport fields)",
    moduleKey: "students",
    docPath: (id) => `organisations/${ORG_ID}/schools/${SCHOOL_1}/students/${id}`,
    listPath: `organisations/${ORG_ID}/schools/${SCHOOL_1}/students`,
    seedDoc: fullStudent,
    makeCreate: fullStudent,
    makeUpdate: () => ({
      transportRouteId: "route_south",
      transportRouteName: "South Line",
      transportTripType: "DROP_ONLY",
      transportMonthlyAmount: 700,
      transportPriorMonthlyAmount: 950,
      transportFeeEffectiveFromMonth: "AUG",
      updatedAt: ts,
    }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false }, // PM-2
  });

  // Also test partial student updates via transport:edit and certificates:edit branches (expression count & field scoping)
  await seedScopedMembers("transport");
  const actors2 = actorDbs();
  await expectBool(
    actors2.EDIT.db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`).update({
      usesTransport: true,
      transportRouteId: "route_south",
      transportRouteName: "South Line",
      transportStopId: "stop_1",
      transportStopName: "Gate",
      transportTripType: "BOTH_WAYS",
      transportMonthlyAmount: 1000,
      transportStartMonth: "APR",
      transportEndMonth: "MAR",
      transportFeeOverridden: false,
      transportOverrideRemark: "",
      transportPriorMonthlyAmount: 0,
      transportFeeEffectiveFromMonth: "",
      updatedAt: ts,
    }),
    true,
    "students transport-only update [transport:edit]"
  );
  await expectBool(
    actors2.EDIT.db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`).update({
      name: "Illegal Name Change",
      updatedAt: ts,
    }),
    false,
    "students non-transport field denied for [transport:edit]"
  );

  // Full-entity update changing all updatable fields at once as OWNER must stay under 1,000 expressions
  const actors3 = actorDbs();
  await expectBool(
    actors3.OWNER.db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`).update({
      classId: "cls_6",
      session: "2027-2028",
      admNo: "ADM901",
      name: "Kavya Verma Updated",
      fatherName: "Suresh Verma Updated",
      motherName: "Meena Verma Updated",
      dob: "2016-05-13",
      mobile: "9876500001",
      secondMobile: "9876500002",
      address: "Lane 9 Updated",
      photoBase64: "",
      className: "6",
      section: "B",
      rollNo: 14,
      admissionDate: "2024-04-02",
      previousSchool: "Secondary Academy",
      siblingGroupId: "sib_2",
      usesTransport: false,
      transportRouteId: "route_east",
      transportRouteName: "East Line",
      transportStopId: "stop_9",
      transportStopName: "Park",
      transportTripType: "BOTH_WAYS",
      transportMonthlyAmount: 1200,
      transportStartMonth: "MAY",
      transportEndMonth: "FEB",
      transportFeeOverridden: false,
      transportOverrideRemark: "Updated",
      transportPriorMonthlyAmount: 900,
      transportFeeEffectiveFromMonth: "SEP",
      status: "LEFT",
      leftDate: "2026-12-01",
      leftReason: "Relocation",
      leftTcNumber: "TC-99",
      leftTcIssuedAtMs: 1700000000000,
      leftBy: OWNER_UID,
      leavingInProgress: false,
      transportHistorySnapshot: "{}",
      leavingHistoryJson: "[]",
      sample: true,
      updatedAt: pastTs(1000),
    }),
    true,
    "students full-entity update (all 41 updatable keys) [OWNER]"
  );
  // Invalid changed field in partial update must still be rejected
  await expectBool(
    actors3.OWNER.db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`).update({
      rollNo: 0,
      updatedAt: pastTs(500),
    }),
    false,
    "students invalid partial update (rollNo=0) denied [OWNER]"
  );

  // marks
  await verifyMatrix({
    name: "marks",
    moduleKey: "marks",
    docPath: (id) => `organisations/${ORG_ID}/schools/${SCHOOL_1}/marks/${id}`,
    listPath: `organisations/${ORG_ID}/schools/${SCHOOL_1}/marks`,
    seedDoc: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_EXAM", rawValue: "88", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_EXAM", rawValue: "88", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ rawValue: "91", updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // markEditLogs (append-only)
  await verifyMatrix({
    name: "markEditLogs",
    moduleKey: "marks",
    docPath: (id) => `organisations/${ORG_ID}/schools/${SCHOOL_1}/markEditLogs/${id}`,
    listPath: `organisations/${ORG_ID}/schools/${SCHOOL_1}/markEditLogs`,
    seedDoc: (uid) => ({ markDocId: "m_1", studentId: "stu_seed", studentName: "Seed Student", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_EXAM", oldValue: "80", newValue: "88", editorUid: uid, editorName: "Editor", clientEditedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ markDocId: "m_1", studentId: "stu_seed", studentName: "Seed Student", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_EXAM", oldValue: "80", newValue: "88", editorUid: uid, editorName: "Editor", clientEditedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ newValue: "99" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // coScholastic
  await verifyMatrix({
    name: "coScholastic",
    moduleKey: "coScholastic",
    docPath: (id) => `organisations/${ORG_ID}/schools/${SCHOOL_1}/coScholastic/${id}`,
    listPath: `organisations/${ORG_ID}/schools/${SCHOOL_1}/coScholastic`,
    seedDoc: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, termNo: 1, areaCode: "WORK_ED", grade: "A", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, termNo: 1, areaCode: "WORK_ED", grade: "A", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ grade: "B", updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // termInfo
  await verifyMatrix({
    name: "termInfo",
    moduleKey: "coScholastic",
    docPath: (id) => `organisations/${ORG_ID}/schools/${SCHOOL_1}/termInfo/${id}`,
    listPath: `organisations/${ORG_ID}/schools/${SCHOOL_1}/termInfo`,
    seedDoc: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, termNo: 1, daysPresent: 90, workingDays: 100, remarks: "Good", promotedTo: "", reportDate: "2026-10-01", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ studentId: "stu_seed", schoolId: SCHOOL_1, termNo: 1, daysPresent: 90, workingDays: 100, remarks: "Good", promotedTo: "", reportDate: "2026-10-01", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ remarks: "Very Good", updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });
});

test("3. Teachers, Timetable & Attendance modules equivalence", async () => {
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);
  const todayEpoch = Math.floor(Date.now() / 86400000);

  // teachers
  await verifyMatrix({
    name: "teachers",
    moduleKey: "teachers",
    docPath: (id) => `organisations/${ORG_ID}/teachers/${id}`,
    listPath: `organisations/${ORG_ID}/teachers`,
    seedDoc: () => ({ name: "Teacher A", mobile: "9000", email: "t@s.co", photoBase64: "", subjects: ["Eng"], schoolIds: [SCHOOL_1], maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: "", createdAt: ts, updatedAt: ts }),
    makeCreate: () => ({ name: "Teacher A", mobile: "9000", email: "t@s.co", photoBase64: "", subjects: ["Eng"], schoolIds: [SCHOOL_1], maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: "", createdAt: ts, updatedAt: ts }),
    makeUpdate: () => ({ name: "Teacher Updated", updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false }, // PM-8
  });

  // periodStructures (keyed by schoolId)
  await verifyMatrix({
    name: "periodStructures",
    moduleKey: "teachers",
    docPath: () => `organisations/${ORG_ID}/periodStructures/${SCHOOL_1}`,
    listPath: `organisations/${ORG_ID}/periodStructures`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ workingDays: ["MON", "TUE"], updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // classAssignments
  await verifyMatrix({
    name: "classAssignments",
    moduleKey: "teachers",
    docPath: (id) => `organisations/${ORG_ID}/classAssignments/${id}`,
    listPath: `organisations/${ORG_ID}/classAssignments`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, className: "5", section: "A", classTeacherId: "tchr_seed", subjectAssignments: [], updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, className: "5", section: "A", classTeacherId: "tchr_seed", subjectAssignments: [], updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ classTeacherId: "t2", updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // subjectRules
  await verifyMatrix({
    name: "subjectRules",
    moduleKey: "teachers",
    docPath: (id) => `organisations/${ORG_ID}/subjectRules/${id}`,
    listPath: `organisations/${ORG_ID}/subjectRules`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, subjectName: "Maths", preferredTimeOfDay: "MORNING", allowDoublePeriod: false, maxOncePerDay: true, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, subjectName: "Maths", preferredTimeOfDay: "MORNING", allowDoublePeriod: false, maxOncePerDay: true, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ maxOncePerDay: false, updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // teacherScopes
  await verifyMatrix({
    name: "teacherScopes",
    moduleKey: "teachers",
    docPath: (id) => `organisations/${ORG_ID}/teacherScopes/${id}`,
    listPath: `organisations/${ORG_ID}/teacherScopes`,
    seedDoc: (uid, role, docId) => ({ uid: docId, teacherId: "tchr_seed", teacherName: "T", assignedClassSectionSubjects: [], classTeacherSections: [], updatedByUid: OWNER_UID, updatedAt: ts }),
    makeCreate: (uid, r, docId) => ({ uid: docId, teacherId: "tchr_seed", teacherName: "T", assignedClassSectionSubjects: [], classTeacherSections: [], updatedByUid: uid, updatedAt: ts }),
    makeUpdate: (uid) => ({ teacherName: "T2", updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // timetableCells
  await verifyMatrix({
    name: "timetableCells",
    moduleKey: "timetable",
    docPath: (id) => `organisations/${ORG_ID}/timetableCells/${id}`,
    listPath: `organisations/${ORG_ID}/timetableCells`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", day: "MON", slotId: "p1", subjectName: "Maths", teacherId: "tchr_seed", teacherName: "T", locked: false, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", day: "MON", slotId: "p1", subjectName: "Maths", teacherId: "tchr_seed", teacherName: "T", locked: false, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ subjectName: "Science", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // timetableLayouts
  await verifyMatrix({
    name: "timetableLayouts",
    moduleKey: "timetable",
    docPath: () => `organisations/${ORG_ID}/timetableLayouts/${SCHOOL_1}`,
    listPath: `organisations/${ORG_ID}/timetableLayouts`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ workingDays: ["MON", "WED"], updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // teacherLeaves
  await verifyMatrix({
    name: "teacherLeaves",
    moduleKey: "timetable",
    docPath: (id) => `organisations/${ORG_ID}/teacherLeaves/${id}`,
    listPath: `organisations/${ORG_ID}/teacherLeaves`,
    seedDoc: (uid) => ({ teacherId: "tchr_seed", teacherName: "T", startDate: todayIso, endDate: todayIso, reasonType: "SICK", reasonNote: "Fever", halfDay: false, halfDaySlotIds: [], status: "PENDING", requestedByUid: uid, requestedByName: "U", approvedByUid: "", approvedByName: "", approvedAtMs: 0, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ teacherId: "tchr_seed", teacherName: "T", startDate: todayIso, endDate: todayIso, reasonType: "SICK", reasonNote: "Fever", halfDay: false, halfDaySlotIds: [], status: "PENDING", requestedByUid: uid, requestedByName: "U", approvedByUid: "", approvedByName: "", approvedAtMs: 0, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "APPROVED", approvedByUid: uid, approvedByName: "U", approvedAtMs: 2000, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false }, // PM-9
  });

  // substitutions
  await verifyMatrix({
    name: "substitutions",
    moduleKey: "timetable",
    docPath: (id) => `organisations/${ORG_ID}/substitutions/${id}`,
    listPath: `organisations/${ORG_ID}/substitutions`,
    seedDoc: (uid) => ({ date: todayIso, day: "MON", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", slotId: "p1", slotLabel: "P1", startMinutes: 480, endMinutes: 520, subjectName: "Maths", absentTeacherId: "tchr_seed", absentTeacherName: "T1", leaveId: "", substituteTeacherId: "t2", substituteTeacherName: "T2", overrideUsed: false, overrideReason: "", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ date: todayIso, day: "MON", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", slotId: "p1", slotLabel: "P1", startMinutes: 480, endMinutes: 520, subjectName: "Maths", absentTeacherId: "tchr_seed", absentTeacherName: "T1", leaveId: "", substituteTeacherId: "t2", substituteTeacherName: "T2", overrideUsed: false, overrideReason: "", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ substituteTeacherId: "t3", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // timetableUndoSnapshots (edit-only even for read!)
  await verifyMatrix({
    name: "timetableUndoSnapshots",
    moduleKey: "timetable",
    docPath: (id) => `organisations/${ORG_ID}/timetableUndoSnapshots/${id}`,
    listPath: `organisations/${ORG_ID}/timetableUndoSnapshots`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", scopeLabel: "All", classNameFilter: "", sectionFilter: "", seedUsed: 1, previousCells: [], affectedCellIds: [], createdByUid: uid, createdByName: "U", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", scopeLabel: "All", classNameFilter: "", sectionFilter: "", seedUsed: 1, previousCells: [], affectedCellIds: [], createdByUid: uid, createdByName: "U", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: () => ({ scopeLabel: "Class 5", updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // teacherAttendance
  await verifyMatrix({
    name: "teacherAttendance",
    moduleKey: "timetable",
    docPath: (id) => `organisations/${ORG_ID}/teacherAttendance/${id}`,
    listPath: `organisations/${ORG_ID}/teacherAttendance`,
    seedDoc: (uid) => ({ date: todayIso, schoolId: SCHOOL_1, teacherId: "tchr_seed", teacherName: "T", status: "PRESENT", note: "", linkedLeaveId: "", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ date: todayIso, schoolId: SCHOOL_1, teacherId: "tchr_seed", teacherName: "T", status: "PRESENT", note: "", linkedLeaveId: "", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "ABSENT", updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // schoolCalendars
  await verifyMatrix({
    name: "schoolCalendars",
    moduleKey: "attendance",
    docPath: (id) => `organisations/${ORG_ID}/schoolCalendars/${id}`,
    listPath: `organisations/${ORG_ID}/schoolCalendars`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", workingDays: ["MON"], holidays: [], halfWorkingDays: [], workingDayExceptions: [], term1StartDate: "2026-04-01", term1EndDate: "2026-09-30", term2StartDate: "2026-10-01", term2EndDate: "2027-03-31", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", workingDays: ["MON"], holidays: [], halfWorkingDays: [], workingDayExceptions: [], term1StartDate: "2026-04-01", term1EndDate: "2026-09-30", term2StartDate: "2026-10-01", term2EndDate: "2027-03-31", updatedByUid: uid, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ workingDays: ["MON", "TUE"], updatedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // studentAttendance
  await verifyMatrix({
    name: "studentAttendance",
    moduleKey: "attendance",
    docPath: (id) => `organisations/${ORG_ID}/studentAttendance/${id}`,
    listPath: `organisations/${ORG_ID}/studentAttendance`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso, dateEpochDay: todayEpoch, entries: { stu_seed: "P" }, presentCount: 1, absentCount: 0, leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso, dateEpochDay: todayEpoch, entries: { stu_seed: "P" }, presentCount: 1, absentCount: 0, leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ entries: { stu_seed: "A" }, presentCount: 0, absentCount: 1, updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // studentAttendanceEditLogs (append-only)
  await verifyMatrix({
    name: "studentAttendanceEditLogs",
    moduleKey: "attendance",
    docPath: (id) => `organisations/${ORG_ID}/studentAttendanceEditLogs/${id}`,
    listPath: `organisations/${ORG_ID}/studentAttendanceEditLogs`,
    seedDoc: (uid) => ({ attendanceDocId: "att_1", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso, editorUid: uid, editorName: "U", summary: "Marked", changes: [{ id: "stu_seed" }], clientEditedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ attendanceDocId: "att_1", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso, editorUid: uid, editorName: "U", summary: "Marked", changes: [{ id: "stu_seed" }], clientEditedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ summary: "Hacked" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });
});

test("4. Fees, Certificates & Cash Book modules equivalence (structures, overrides, receipts, entries, closings)", async () => {
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);

  // feeStructures
  await verifyMatrix({
    name: "feeStructures",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/feeStructures/${id}`,
    listPath: `organisations/${ORG_ID}/feeStructures`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", monthOrder: ["APR"], chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"], tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [], frozenPastCellAmountsByClass: {}, maxConcessionPercentWithoutAdminApproval: 20, messageTemplates: {}, updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", monthOrder: ["APR"], chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"], tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [], frozenPastCellAmountsByClass: {}, maxConcessionPercentWithoutAdminApproval: 20, messageTemplates: {}, updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ maxConcessionPercentWithoutAdminApproval: 10, updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // studentFeeOverrides
  await verifyMatrix({
    name: "studentFeeOverrides",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/studentFeeOverrides/${id}`,
    listPath: `organisations/${ORG_ID}/studentFeeOverrides`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentName: "Seed Student", cellOverrides: {}, remark: "Merit scholarship", updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentName: "Seed Student", cellOverrides: {}, remark: "Merit scholarship", updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ remark: "Updated scholarship", updatedByUid: uid, updatedByName: "Fee Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // feeReceipts (create + cancel only; no delete)
  const makeReceipt = (uid, r = "X") => ({
    schoolId: SCHOOL_1, session: "2026-2027", receiptNumber: `REC-${r}-001`, deviceNodeCode: "D1", sequenceNo: 1,
    receiptDateIso: todayIso, studentId: "stu_seed", studentName: "Seed Student", studentAdmNo: "ADM001", fatherName: "Parent",
    className: "5", section: "A", rollNo: 1, lineItems: [{ id: "li1", amount: 1000 }],
    totalBeforeConcession: 1000, concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT",
    concessionTargetLineId: "", concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
    concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "", concessionApprovedByAdminName: "",
    netPayableAmount: 1000, amountPaid: 1000, balanceDueOnReceipt: 0, paymentMode: "CASH", paymentNote: "",
    status: "ISSUED", receivedByUid: uid, receivedByName: "Fee Clerk", issuedAtMs: 1000,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
  });
  await verifyMatrix({
    name: "feeReceipts (save & cancel)",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/feeReceipts/${id}`,
    listPath: `organisations/${ORG_ID}/feeReceipts`,
    seedDoc: makeReceipt,
    makeCreate: makeReceipt,
    makeUpdate: (uid) => ({ status: "CANCELLED", cancelledAtMs: 2000, cancelledByUid: uid, cancelledByName: "Clerk", cancelReason: "Wrong entry", updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // feeMessageSentLogs, schoolNotices, feeAuditLogs
  await verifyMatrix({
    name: "feeMessageSentLogs",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/feeMessageSentLogs/${id}`,
    listPath: `organisations/${ORG_ID}/feeMessageSentLogs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentName: "Seed", className: "5", section: "A", guardianName: "Parent", normalizedMobile: "919000000002", messageType: "FEE_DUE_REMINDER", contextKey: "DUE_AUG", messageText: "Fee due Rs 1000", channel: "WHATSAPP", sentByUid: uid, sentByName: "Clerk", sentAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentName: "Seed", className: "5", section: "A", guardianName: "Parent", normalizedMobile: "919000000002", messageType: "FEE_DUE_REMINDER", contextKey: "DUE_AUG", messageText: "Fee due Rs 1000", channel: "WHATSAPP", sentByUid: uid, sentByName: "Clerk", sentAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ messageText: "Updated text", sentByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "schoolNotices",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/schoolNotices/${id}`,
    listPath: `organisations/${ORG_ID}/schoolNotices`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, title: "Fee Notice", bodyText: "Pay by 10th", noticeDateIso: todayIso, createdByUid: uid, createdByName: "Clerk", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, title: "Fee Notice", bodyText: "Pay by 10th", noticeDateIso: todayIso, createdByUid: uid, createdByName: "Clerk", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ bodyText: "Pay by 15th", createdByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "feeAuditLogs",
    moduleKey: "fees",
    docPath: (id) => `organisations/${ORG_ID}/feeAuditLogs/${id}`,
    listPath: `organisations/${ORG_ID}/feeAuditLogs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", action: "RECEIPT_ISSUED", targetId: "r1", studentId: "stu_seed", studentName: "Seed", summary: "Issued", actorUid: uid, actorName: "Clerk", clientCreatedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", action: "RECEIPT_ISSUED", targetId: "r1", studentId: "stu_seed", studentName: "Seed", summary: "Issued", actorUid: uid, actorName: "Clerk", clientCreatedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ summary: "Changed" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // schoolCertificates
  await verifyMatrix({
    name: "schoolCertificates",
    moduleKey: "certificates",
    docPath: (id) => `organisations/${ORG_ID}/schoolCertificates/${id}`,
    listPath: `organisations/${ORG_ID}/schoolCertificates`,
    seedDoc: (uid, r = "X") => ({ schoolId: SCHOOL_1, session: "2026-2027", certificateType: "BONAFIDE", certificateNumber: `CERT-${r}-1`, deviceNodeCode: "D1", sequenceNo: 1, issueDateIso: todayIso, studentId: "stu_seed", studentName: "Seed Student", studentAdmNo: "ADM001", fatherName: "Parent", motherName: "Mother", dob: "2015-01-01", className: "5", section: "A", rollNo: 1, admissionDate: "2024-04-01", address: "Street", reasonForLeaving: "", lastAttendanceDateIso: todayIso, conduct: "Good", promotionStatus: "Promoted", feeDuesStatus: "Cleared", remarks: "", status: "ISSUED", issuedByUid: uid, issuedByName: "Clerk", issuedAtMs: 1000, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", reissuedFromCertId: "", reissuedFromCertNumber: "", createdAt: ts, updatedAt: ts }),
    makeCreate: (uid, r) => ({ schoolId: SCHOOL_1, session: "2026-2027", certificateType: "BONAFIDE", certificateNumber: `CERT-${r}-1`, deviceNodeCode: "D1", sequenceNo: 1, issueDateIso: todayIso, studentId: "stu_seed", studentName: "Seed Student", studentAdmNo: "ADM001", fatherName: "Parent", motherName: "Mother", dob: "2015-01-01", className: "5", section: "A", rollNo: 1, admissionDate: "2024-04-01", address: "Street", reasonForLeaving: "", lastAttendanceDateIso: todayIso, conduct: "Good", promotionStatus: "Promoted", feeDuesStatus: "Cleared", remarks: "", status: "ISSUED", issuedByUid: uid, issuedByName: "Clerk", issuedAtMs: 1000, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", reissuedFromCertId: "", reissuedFromCertNumber: "", createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "CANCELLED", cancelledAtMs: 2000, cancelledByUid: uid, cancelledByName: "Clerk", cancelReason: "Typo", updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // cashBookSettings, cashBookEntries, cashBookDayClosings, cashBookAuditLogs
  await verifyMatrix({
    name: "cashBookSettings",
    moduleKey: "cashBook",
    docPath: () => `organisations/${ORG_ID}/cashBookSettings/cbset_${SCHOOL_1}`,
    listPath: `organisations/${ORG_ID}/cashBookSettings`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, expenseCategories: ["Stationery"], otherIncomeCategories: ["Grant"], expenseApprovalLimitRs: 5000, defaultOpeningBalanceRs: 0, updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, expenseCategories: ["Stationery"], otherIncomeCategories: ["Grant"], expenseApprovalLimitRs: 5000, defaultOpeningBalanceRs: 0, updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ expenseCategories: ["Stationery", "Repairs"], updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  const makeCbEntry = (uid) => ({
    schoolId: SCHOOL_1, dateIso: todayIso, entryType: "EXPENSE", category: "Stationery", amount: 850,
    paymentMode: "CASH", note: "Chalks", billPhotoBase64: "", status: "ACTIVE",
    approvedByAdminUid: "", approvedByAdminName: "", approvalNote: "",
    createdByUid: uid, createdByName: "Clerk", createdAtMs: 1000,
    updatedByUid: uid, updatedByName: "Clerk", lastEditReason: "", clientEditedAtMs: 1000,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
  });
  await verifyMatrix({
    name: "cashBookEntries",
    moduleKey: "cashBook",
    docPath: (id) => `organisations/${ORG_ID}/cashBookEntries/${id}`,
    listPath: `organisations/${ORG_ID}/cashBookEntries`,
    seedDoc: makeCbEntry,
    makeCreate: makeCbEntry,
    makeUpdate: (uid) => ({ amount: 900, lastEditReason: "Bill updated", updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "cashBookDayClosings",
    moduleKey: "cashBook",
    docPath: (id) => `organisations/${ORG_ID}/cashBookDayClosings/${id}`,
    listPath: `organisations/${ORG_ID}/cashBookDayClosings`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, dateIso: todayIso, openingCashBalance: 1000, cashInTotal: 500, cashOutTotal: 200, expectedClosingCash: 1300, countedCash: 1300, cashDifference: 0, nonCashInTotal: 0, nonCashOutTotal: 0, note: "Balanced", closedByUid: uid, closedByName: "Clerk", closedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, dateIso: todayIso, openingCashBalance: 1000, cashInTotal: 500, cashOutTotal: 200, expectedClosingCash: 1300, countedCash: 1300, cashDifference: 0, nonCashInTotal: 0, nonCashOutTotal: 0, note: "Balanced", closedByUid: uid, closedByName: "Clerk", closedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ note: "Recounted", closedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "cashBookAuditLogs",
    moduleKey: "cashBook",
    docPath: (id) => `organisations/${ORG_ID}/cashBookAuditLogs/${id}`,
    listPath: `organisations/${ORG_ID}/cashBookAuditLogs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, action: "ENTRY_CREATED", targetId: "cbe1", dateIso: todayIso, amount: 850, reason: "", summary: "Stationery", actorUid: uid, actorName: "Clerk", clientCreatedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, action: "ENTRY_CREATED", targetId: "cbe1", dateIso: todayIso, amount: 850, reason: "", summary: "Stationery", actorUid: uid, actorName: "Clerk", clientCreatedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ summary: "Modified" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });
});

test("5. Enquiry, Exams, Stock & Transport modules equivalence (routes, vehicles, settings)", async () => {
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);

  // enquirySettings & admissionEnquiries
  await verifyMatrix({
    name: "enquirySettings",
    moduleKey: "enquiry",
    docPath: (id) => `organisations/${ORG_ID}/enquirySettings/${id}`,
    listPath: `organisations/${ORG_ID}/enquirySettings`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, sources: ["Walk-in"], whatsappTemplate: "Hello", updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, sources: ["Walk-in"], whatsappTemplate: "Hello", updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ sources: ["Walk-in", "Referral"], updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "admissionEnquiries",
    moduleKey: "enquiry",
    docPath: (id) => `organisations/${ORG_ID}/admissionEnquiries/${id}`,
    listPath: `organisations/${ORG_ID}/admissionEnquiries`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", childName: "Rohan", classWanted: "1", guardianName: "Mohan", mobile: "9000000011", source: "Walk-in", notes: "", enquiryDateIso: todayIso, nextFollowUpDateIso: todayIso, status: "NEW", lostReason: "", convertedStudentDocId: "", convertedStudentAdmNo: "", convertedAtMs: 0, createdByUid: uid, createdByName: "Desk", createdAtMs: 1000, updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", childName: "Rohan", classWanted: "1", guardianName: "Mohan", mobile: "9000000011", source: "Walk-in", notes: "", enquiryDateIso: todayIso, nextFollowUpDateIso: todayIso, status: "NEW", lostReason: "", convertedStudentDocId: "", convertedStudentAdmNo: "", convertedAtMs: 0, createdByUid: uid, createdByName: "Desk", createdAtMs: 1000, updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "CONTACTED", updatedByUid: uid, updatedByName: "Desk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // exams: examSchedules, examRooms, examSeatings, examInvigilatorDuties
  await verifyMatrix({
    name: "examSchedules",
    moduleKey: "exams",
    docPath: (id) => `organisations/${ORG_ID}/examSchedules/${id}`,
    listPath: `organisations/${ORG_ID}/examSchedules`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examType: "HALF_YEARLY", title: "Half Yearly", entries: [], withholdAdmitCardAboveDuesRs: 0, admitCardOverrideStudentIds: [], admitCardInstructions: "", createdByUid: uid, updatedByUid: uid, updatedByName: "Exam", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examType: "HALF_YEARLY", title: "Half Yearly", entries: [], withholdAdmitCardAboveDuesRs: 0, admitCardOverrideStudentIds: [], admitCardInstructions: "", createdByUid: uid, updatedByUid: uid, updatedByName: "Exam", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ title: "Half Yearly Updated", updatedByUid: uid, updatedByName: "Exam", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "examRooms",
    moduleKey: "exams",
    docPath: (id) => `organisations/${ORG_ID}/examRooms/${id}`,
    listPath: `organisations/${ORG_ID}/examRooms`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, roomName: "Hall A", capacity: 40, active: true, updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, roomName: "Hall A", capacity: 40, active: true, updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ capacity: 45, updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "examSeatings",
    moduleKey: "exams",
    docPath: (id) => `organisations/${ORG_ID}/examSeatings/${id}`,
    listPath: `organisations/${ORG_ID}/examSeatings`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", allocationMode: "BY_ROLL_NUMBER", includedClasses: ["5"], roomIds: ["rm_1"], allocations: [], unallocatedStudentIds: [], updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", allocationMode: "BY_ROLL_NUMBER", includedClasses: ["5"], roomIds: ["rm_1"], allocations: [], unallocatedStudentIds: [], updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ allocationMode: "MIXED_BY_CLASS", updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "examInvigilatorDuties",
    moduleKey: "exams",
    docPath: (id) => `organisations/${ORG_ID}/examInvigilatorDuties/${id}`,
    listPath: `organisations/${ORG_ID}/examInvigilatorDuties`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", examTitle: "HY", dateIso: todayIso, startTime: "09:00", endTime: "12:00", roomId: "rm_1", roomName: "Hall A", teacherId: "tchr_seed", teacherUid: "", teacherName: "T", assignedManually: false, updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", examTitle: "HY", dateIso: todayIso, startTime: "09:00", endTime: "12:00", roomId: "rm_1", roomName: "Hall A", teacherId: "tchr_seed", teacherUid: "", teacherName: "T", assignedManually: false, updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ assignedManually: true, updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // stockTransactions
  await verifyMatrix({
    name: "stockTransactions",
    moduleKey: "stock",
    docPath: (id) => `organisations/${ORG_ID}/stockTransactions/${id}`,
    listPath: `organisations/${ORG_ID}/stockTransactions`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", itemId: "item_book", itemName: "Notebook", txType: "STOCK_IN", dateIso: todayIso, quantityDelta: 50, unitCostRs: 20, totalCostRs: 1000, supplier: "Books Co", reason: "", createdByUid: uid, createdByName: "Store", createdAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", itemId: "item_book", itemName: "Notebook", txType: "STOCK_IN", dateIso: todayIso, quantityDelta: 50, unitCostRs: 20, totalCostRs: 1000, supplier: "Books Co", reason: "", createdByUid: uid, createdByName: "Store", createdAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ quantityDelta: 100 }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // transportRoutes, transportVehicleDocuments, transportSettings
  await verifyMatrix({
    name: "transportRoutes",
    moduleKey: "transport",
    docPath: (id) => `organisations/${ORG_ID}/transportRoutes/${id}`,
    listPath: `organisations/${ORG_ID}/transportRoutes`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, routeName: "North Route", vehicleNumber: "UP01AB1234", vehicleType: "Bus", seatCapacity: 40, driverName: "Mohan", driverPhone: "9800000001", monthlyFeeRs: 1000, pickupOnlyFeeRs: 650, dropOnlyFeeRs: 600, vehicleOwnership: "RENTED", ownerContractorName: "Travels", ownerContractorPhone: "9800000002", monthlyRentRs: 18000, driverLicenceNo: "DL123", driverLicenceExpiryIso: "2029-12-31", conductorName: "Sohan", conductorPhone: "9800000003", stops: [], active: true, updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, routeName: "North Route", vehicleNumber: "UP01AB1234", vehicleType: "Bus", seatCapacity: 40, driverName: "Mohan", driverPhone: "9800000001", monthlyFeeRs: 1000, pickupOnlyFeeRs: 650, dropOnlyFeeRs: 600, vehicleOwnership: "RENTED", ownerContractorName: "Travels", ownerContractorPhone: "9800000002", monthlyRentRs: 18000, driverLicenceNo: "DL123", driverLicenceExpiryIso: "2029-12-31", conductorName: "Sohan", conductorPhone: "9800000003", stops: [], active: true, updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ monthlyFeeRs: 1100, updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "transportVehicleDocuments",
    moduleKey: "transport",
    docPath: (id) => `organisations/${ORG_ID}/transportVehicleDocuments/${id}`,
    listPath: `organisations/${ORG_ID}/transportVehicleDocuments`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, routeId: "route_1", vehicleNumber: "UP01AB1234", docType: "INSURANCE", documentNumber: "INS-01", expiryDateIso: "2028-01-01", photoBase64: "", note: "", updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, routeId: "route_1", vehicleNumber: "UP01AB1234", docType: "INSURANCE", documentNumber: "INS-01", expiryDateIso: "2028-01-01", photoBase64: "", note: "", updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ note: "Renewed", updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "transportSettings",
    moduleKey: "transport",
    docPath: (id) => `organisations/${ORG_ID}/transportSettings/${id}`,
    listPath: `organisations/${ORG_ID}/transportSettings`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, expenseCategories: ["Diesel"], updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, expenseCategories: ["Diesel"], updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ expenseCategories: ["Diesel", "Repair"], updatedByUid: uid, updatedByName: "Clerk", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });
});

test("6. Salary (owner-first) & Session Promotion / Logs equivalence", async () => {
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);

  // Notice ADMIN without salary perm is DENIED on salary collections!
  await verifyMatrix({
    name: "salaryRuleConfigs (ADMIN needs explicit salary perm)",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/salaryRuleConfigs/${id}`,
    listPath: `organisations/${ORG_ID}/salaryRuleConfigs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, perDayBasis: "FIXED_30_DAYS", freeLeavesPerMonth: 2, halfDayAbsenceWeight: 0.5, halfDayConsumesFreeLeave: true, lateDaysPerHalfDayPenalty: 3, fixedPerAbsentDayDeductionRs: 0, defaultAllowances: [], defaultDeductions: [], allowTeachersToViewOwnSlips: false, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, perDayBasis: "FIXED_30_DAYS", freeLeavesPerMonth: 2, halfDayAbsenceWeight: 0.5, halfDayConsumesFreeLeave: true, lateDaysPerHalfDayPenalty: 3, fixedPerAbsentDayDeductionRs: 0, defaultAllowances: [], defaultDeductions: [], allowTeachersToViewOwnSlips: false, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ freeLeavesPerMonth: 3, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "staffSalaryProfiles",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/staffSalaryProfiles/${id}`,
    listPath: `organisations/${ORG_ID}/staffSalaryProfiles`,
    seedDoc: (uid) => ({ staffId: "stf_1", staffName: "Staff One", designation: "Teacher", isTeachingStaff: true, linkedMemberUid: "", joiningDateIso: "2024-04-01", allSchools: false, schoolIds: [SCHOOL_1], primarySchoolId: SCHOOL_1, basicMonthlySalaryRs: 25000, allowances: [], fixedDeductions: [], active: true, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ staffId: "stf_1", staffName: "Staff One", designation: "Teacher", isTeachingStaff: true, linkedMemberUid: "", joiningDateIso: "2024-04-01", allSchools: false, schoolIds: [SCHOOL_1], primarySchoolId: SCHOOL_1, basicMonthlySalaryRs: 25000, allowances: [], fixedDeductions: [], active: true, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ basicMonthlySalaryRs: 26000, updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "salaryMonthlyRecords",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/salaryMonthlyRecords/${id}`,
    listPath: `organisations/${ORG_ID}/salaryMonthlyRecords`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", staffId: "stf_1", staffName: "Staff One", designation: "Teacher", staffUid: "", joiningDateIso: "2024-04-01", workingDaysInMonth: 26, presentDays: 25, absentDays: 1, onLeaveDays: 0, halfDays: 0, lateDays: 0, freeLeavesApplied: 1, unpaidAbsenceDays: 0, perDayRateRs: 833, basicSalaryRs: 25000, allowances: [], totalAllowancesRs: 0, grossEarningsRs: 25000, attendanceDeductionRs: 0, fixedDeductions: [], totalFixedDeductionsRs: 0, advanceDeductionRs: 0, linkedAdvanceIds: [], manualAdjustmentRs: 0, adjustmentRemark: "", netPayableRs: 25000, status: "PENDING", paidDateIso: "", paymentMode: "CASH", paymentReference: "", teacherSelfViewEnabled: false, lastLockOverrideReason: "", updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", staffId: "stf_1", staffName: "Staff One", designation: "Teacher", staffUid: "", joiningDateIso: "2024-04-01", workingDaysInMonth: 26, presentDays: 25, absentDays: 1, onLeaveDays: 0, halfDays: 0, lateDays: 0, freeLeavesApplied: 1, unpaidAbsenceDays: 0, perDayRateRs: 833, basicSalaryRs: 25000, allowances: [], totalAllowancesRs: 0, grossEarningsRs: 25000, attendanceDeductionRs: 0, fixedDeductions: [], totalFixedDeductionsRs: 0, advanceDeductionRs: 0, linkedAdvanceIds: [], manualAdjustmentRs: 0, adjustmentRemark: "", netPayableRs: 25000, status: "PENDING", paidDateIso: "", paymentMode: "CASH", paymentReference: "", teacherSelfViewEnabled: false, lastLockOverrideReason: "", updatedByUid: uid, updatedByName: "Pay", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "PAID", paidDateIso: todayIso, updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "staffSalaryAdvances",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/staffSalaryAdvances/${id}`,
    listPath: `organisations/${ORG_ID}/staffSalaryAdvances`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, staffId: "stf_1", staffName: "Staff One", staffUid: "", advanceDateIso: todayIso, principalAmountRs: 5000, monthlyInstalmentRs: 1000, repaidAmountRs: 0, repayments: [], paymentMode: "CASH", note: "", status: "ACTIVE", createdByUid: uid, createdByName: "Pay", updatedByUid: uid, clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, staffId: "stf_1", staffName: "Staff One", staffUid: "", advanceDateIso: todayIso, principalAmountRs: 5000, monthlyInstalmentRs: 1000, repaidAmountRs: 0, repayments: [], paymentMode: "CASH", note: "", status: "ACTIVE", createdByUid: uid, createdByName: "Pay", updatedByUid: uid, clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ repaidAmountRs: 1000, updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "salaryMonthLocks (OWNER-only write/delete)",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/salaryMonthLocks/${id}`,
    listPath: `organisations/${ORG_ID}/salaryMonthLocks`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", locked: true, lockedByUid: uid, lockedByName: "Owner", lockedAtMs: 1000, note: "Closed", updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", locked: true, lockedByUid: uid, lockedByName: "Owner", lockedAtMs: 1000, note: "Closed", updatedByUid: uid, clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ note: "Reopened note", updatedByUid: uid, clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "salaryAuditLogs",
    moduleKey: "salary",
    docPath: (id) => `organisations/${ORG_ID}/salaryAuditLogs/${id}`,
    listPath: `organisations/${ORG_ID}/salaryAuditLogs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", staffId: "stf_1", staffName: "Staff One", action: "PAID", reason: "", summary: "Paid August", amountRs: 25000, actorUid: uid, actorName: "Pay", clientCreatedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, yearMonth: "2026-08", staffId: "stf_1", staffName: "Staff One", action: "PAID", reason: "", summary: "Paid August", amountRs: 25000, actorUid: uid, actorName: "Pay", clientCreatedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ summary: "Hacked" }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // sessionPromotion: schoolClassOrders, sessionTransitions, promotionRecords
  await verifyMatrix({
    name: "schoolClassOrders",
    moduleKey: "sessionPromotion",
    docPath: () => `organisations/${ORG_ID}/schoolClassOrders/${SCHOOL_1}`,
    listPath: `organisations/${ORG_ID}/schoolClassOrders`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, orderedClassNames: ["1", "2"], updatedByUid: uid, updatedByName: "Promo", clientEditedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, orderedClassNames: ["1", "2"], updatedByUid: uid, updatedByName: "Promo", clientEditedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ orderedClassNames: ["1", "2", "3"], updatedByUid: uid, updatedByName: "Promo", clientEditedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "sessionTransitions",
    moduleKey: "sessionPromotion",
    docPath: (id) => `organisations/${ORG_ID}/sessionTransitions/${id}`,
    listPath: `organisations/${ORG_ID}/sessionTransitions`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, fromSession: "2026-2027", toSession: "2027-2028", startDateIso: "2027-04-01", endDateIso: "2028-03-31", status: "COMPLETED", copyOptions: {}, totalStudentsEvaluated: 10, promotedCount: 9, gracePromotedCount: 1, detainedCount: 0, leftCount: 0, passedOutCount: 0, totalDuesCarriedForwardRs: 0, totalBatches: 1, completedBatches: 1, createdStudentDocIds: [], createdFeeOverrideDocIds: [], createdPromotionRecordIds: [], createdFeeStructureDocId: "", createdCalendarDocId: "", previousCurrentSession: "2026-2027", previousSessionsCsv: "2026-2027", appliedByUid: uid, appliedByName: "Promo", appliedAtMs: 1000, undoExpiresAtMs: 99999999, undoneByUid: "", undoneByName: "", undoneAtMs: 0, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, fromSession: "2026-2027", toSession: "2027-2028", startDateIso: "2027-04-01", endDateIso: "2028-03-31", status: "COMPLETED", copyOptions: {}, totalStudentsEvaluated: 10, promotedCount: 9, gracePromotedCount: 1, detainedCount: 0, leftCount: 0, passedOutCount: 0, totalDuesCarriedForwardRs: 0, totalBatches: 1, completedBatches: 1, createdStudentDocIds: [], createdFeeOverrideDocIds: [], createdPromotionRecordIds: [], createdFeeStructureDocId: "", createdCalendarDocId: "", previousCurrentSession: "2026-2027", previousSessionsCsv: "2026-2027", appliedByUid: uid, appliedByName: "Promo", appliedAtMs: 1000, undoExpiresAtMs: 99999999, undoneByUid: "", undoneByName: "", undoneAtMs: 0, updatedAt: ts }),
    makeUpdate: () => ({ status: "COMPLETED", updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "promotionRecords",
    moduleKey: "sessionPromotion",
    docPath: (id) => `organisations/${ORG_ID}/promotionRecords/${id}`,
    listPath: `organisations/${ORG_ID}/promotionRecords`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, transitionId: "tr_1", fromSession: "2026-2027", toSession: "2027-2028", oldStudentDocId: "stu_seed", newStudentDocId: "stu_new", admNo: "ADM001", studentName: "Seed Student", fatherName: "Parent", mobile: "9000", fromClassName: "5", fromSection: "A", fromRollNo: 1, toClassName: "6", toSection: "A", toRollNo: 1, annualPercent: 85, annualResultStatus: "PASS", decision: "PROMOTED", isAlumni: false, graceRemark: "", graceApprovedByUid: "", graceApprovedByName: "", carriedForwardDueRs: 0, confirmedByUid: uid, confirmedByName: "Promo", confirmedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, transitionId: "tr_1", fromSession: "2026-2027", toSession: "2027-2028", oldStudentDocId: "stu_seed", newStudentDocId: "stu_new", admNo: "ADM001", studentName: "Seed Student", fatherName: "Parent", mobile: "9000", fromClassName: "5", fromSection: "A", fromRollNo: 1, toClassName: "6", toSection: "A", toRollNo: 1, annualPercent: 85, annualResultStatus: "PASS", decision: "PROMOTED", isAlumni: false, graceRemark: "", graceApprovedByUid: "", graceApprovedByName: "", carriedForwardDueRs: 0, confirmedByUid: uid, confirmedByName: "Promo", confirmedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ toRollNo: 2, confirmedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // bulkImportLogs & backupExportLogs (OWNER-only read/create/delete; no update)
  await verifyMatrix({
    name: "bulkImportLogs (owner only)",
    moduleKey: "students",
    docPath: (id) => `organisations/${ORG_ID}/bulkImportLogs/${id}`,
    listPath: `organisations/${ORG_ID}/bulkImportLogs`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", fileName: "stu.csv", totalRows: 10, addedCount: 10, updatedCount: 0, skippedCount: 0, errorCount: 0, updateMatchingEnabled: false, actorUid: uid, actorName: "Owner", importedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", fileName: "stu.csv", totalRows: 10, addedCount: 10, updatedCount: 0, skippedCount: 0, errorCount: 0, updateMatchingEnabled: false, actorUid: uid, actorName: "Owner", importedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ totalRows: 11 }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "backupExportLogs (owner only)",
    moduleKey: "settings",
    docPath: (id) => `organisations/${ORG_ID}/backupExportLogs/${id}`,
    listPath: `organisations/${ORG_ID}/backupExportLogs`,
    seedDoc: (uid) => ({ scope: "SCHOOL", schoolId: SCHOOL_1, fileName: "bak.zip", includedSalaryCsv: false, studentCount: 10, receiptCount: 2, actorUid: uid, actorName: "Owner", actorRole: "OWNER", exportedAtMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ scope: "SCHOOL", schoolId: SCHOOL_1, fileName: "bak.zip", includedSalaryCsv: false, studentCount: 10, receiptCount: 2, actorUid: uid, actorName: "Owner", actorRole: "OWNER", exportedAtMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ studentCount: 11 }),
    allowRead:   { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });
});

test("7. Class Diary, Birthdays, Student Remarks, PTM, Gate & Remote Config equivalence", async () => {
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);

  // classDiaryEntries (author or OWNER update/delete)
  await verifyMatrix({
    name: "classDiaryEntries",
    moduleKey: "classDiary",
    docPath: (id) => `organisations/${ORG_ID}/classDiaryEntries/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths", classwork: "Ch 1", homework: "Ex 1.1", note: "", photoBase64: "", authorUid: uid, authorName: "Author", createdAtMs: 1000, updatedByUid: uid, updatedByName: "Author", updatedAtMs: 1000, editHistory: [], createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths", classwork: "Ch 1", homework: "Ex 1.1", note: "", photoBase64: "", authorUid: uid, authorName: "Author", createdAtMs: 1000, updatedByUid: uid, updatedByName: "Author", updatedAtMs: 1000, editHistory: [], createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ homework: "Ex 1.2", updatedByUid: uid, updatedByName: "Author", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false }, // ADMIN/EDIT are not author of OWNER-seeded doc!
  });

  // classDiaryHistory
  await verifyMatrix({
    name: "classDiaryHistory",
    moduleKey: "classDiary",
    docPath: (id) => `organisations/${ORG_ID}/classDiaryHistory/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", entryId: "de_1", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths", action: "CREATED", classwork: "Ch 1", homework: "Ex 1.1", note: "", previousClasswork: "", previousHomework: "", previousNote: "", actorUid: uid, actorName: "Author", timestampMs: 1000, createdAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", entryId: "de_1", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths", action: "CREATED", classwork: "Ch 1", homework: "Ex 1.1", note: "", previousClasswork: "", previousHomework: "", previousNote: "", actorUid: uid, actorName: "Author", timestampMs: 1000, createdAt: ts }),
    makeUpdate: () => ({ homework: "Edited" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // schoolBirthdayConfigs & birthdayWishes (students/teachers)
  await verifyMatrix({
    name: "schoolBirthdayConfigs",
    moduleKey: "students",
    docPath: () => `organisations/${ORG_ID}/schoolBirthdayConfigs/${SCHOOL_1}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, birthdayWishesEnabled: true, wishTemplateEn: "Happy Birthday!", wishTemplateHi: "जन्मदिन की शुभकामनाएँ!", excludedStudentKeys: [], excludedTeacherIds: [], staffDobByTeacherId: {}, updatedByUid: uid, updatedByName: "Clerk", updatedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, birthdayWishesEnabled: true, wishTemplateEn: "Happy Birthday!", wishTemplateHi: "जन्मदिन की शुभकामनाएँ!", excludedStudentKeys: [], excludedTeacherIds: [], staffDobByTeacherId: {}, updatedByUid: uid, updatedByName: "Clerk", updatedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ birthdayWishesEnabled: false, updatedByUid: uid, updatedByName: "Clerk", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  await verifyMatrix({
    name: "birthdayWishes",
    moduleKey: "students",
    docPath: (id) => `organisations/${ORG_ID}/birthdayWishes/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, personType: "STUDENT", personId: "stu_seed", personName: "Seed Student", celebrationDateIso: todayIso, celebrationYear: 2026, wishedByUid: uid, wishedByName: "Clerk", wishedAtMs: 1000, channel: "WHATSAPP", updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, personType: "STUDENT", personId: "stu_seed", personName: "Seed Student", celebrationDateIso: todayIso, celebrationYear: 2026, wishedByUid: uid, wishedByName: "Clerk", wishedAtMs: 1000, channel: "WHATSAPP", updatedAt: ts }),
    makeUpdate: (uid) => ({ channel: "CARD", wishedByUid: uid, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
  });

  // studentRemarks (cancel-with-reason only; no delete)
  await verifyMatrix({
    name: "studentRemarks",
    moduleKey: "studentRemarks",
    docPath: (id) => `organisations/${ORG_ID}/studentRemarks/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", rollNo: 1, dateIso: todayIso, category: "Academic", note: "Doing well", followUpDateIso: "", followUpCompleted: false, followUpCompletedNote: "", status: "ACTIVE", cancelledReason: "", cancelledByUid: "", cancelledByName: "", cancelledAtMs: 0, authorUid: uid, authorName: "Teacher", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", rollNo: 1, dateIso: todayIso, category: "Academic", note: "Doing well", followUpDateIso: "", followUpCompleted: false, followUpCompletedNote: "", status: "ACTIVE", cancelledReason: "", cancelledByUid: "", cancelledByName: "", cancelledAtMs: 0, authorUid: uid, authorName: "Teacher", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "CANCELLED", cancelledReason: "Wrong student", cancelledByUid: uid, cancelledByName: "Clerk", cancelledAtMs: 2000, updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // studentRemarkCategories (OWNER write, any remarks viewer read)
  await verifyMatrix({
    name: "studentRemarkCategories",
    moduleKey: "studentRemarks",
    docPath: () => `organisations/${ORG_ID}/studentRemarkCategories/${SCHOOL_1}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, categories: ["Academic", "Discipline"], hideSummaryPdfFromNonAdmins: false, updatedByUid: uid, updatedByName: "Owner", updatedAtMs: 1000, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, categories: ["Academic", "Discipline"], hideSummaryPdfFromNonAdmins: false, updatedByUid: uid, updatedByName: "Owner", updatedAtMs: 1000, updatedAt: ts }),
    makeUpdate: (uid) => ({ hideSummaryPdfFromNonAdmins: true, updatedByUid: uid, updatedByName: "Owner", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // parentMeetings
  await verifyMatrix({
    name: "parentMeetings",
    moduleKey: "studentRemarks",
    docPath: (id) => `organisations/${ORG_ID}/parentMeetings/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", title: "PTM 1", dateIso: todayIso, timeLabel: "10 AM", className: "5", section: "A", agenda: "Result discussion", entries: [], createdByUid: uid, createdByName: "Teacher", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, session: "2026-2027", title: "PTM 1", dateIso: todayIso, timeLabel: "10 AM", className: "5", section: "A", agenda: "Result discussion", entries: [], createdByUid: uid, createdByName: "Teacher", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: () => ({ agenda: "Updated agenda", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // studentAuthorizedPickups (studentRegister write; gate/students/studentRegister read)
  await verifyMatrix({
    name: "studentAuthorizedPickups",
    moduleKey: "studentRegister",
    docPath: (id) => `organisations/${ORG_ID}/studentAuthorizedPickups/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", personName: "Father Name", relation: "Father", mobile: "9000000002", photoBase64: "", updatedByUid: uid, updatedByName: "Reg", updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", personName: "Father Name", relation: "Father", mobile: "9000000002", photoBase64: "", updatedByUid: uid, updatedByName: "Reg", updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ mobile: "9111111111", updatedByUid: uid, updatedByName: "Reg", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // gatePasses (append-only; no update/delete)
  await verifyMatrix({
    name: "gatePasses",
    moduleKey: "gate",
    docPath: (id) => `organisations/${ORG_ID}/gatePasses/${id}`,
    seedDoc: (uid, r = "X") => ({ passNumber: `GP-${r}-01`, schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, leaveTime: "12:00 PM", studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", rollNo: 1, reason: "Medical visit", pickupPersonId: "pk1", pickupPersonName: "Parent", pickupRelation: "Father", pickupMobile: "9000", isOneTimePickup: false, oneTimeNote: "", guardianPhoneConfirmed: true, approvedByUid: OWNER_UID, approvedByName: "Principal", markedHalfDayAttendance: false, attendanceNote: "", createdByUid: uid, createdByName: "Gate", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid, r) => ({ passNumber: `GP-${r}-01`, schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, leaveTime: "12:00 PM", studentId: "stu_seed", studentAdmNo: "ADM001", studentName: "Seed", className: "5", section: "A", rollNo: 1, reason: "Medical visit", pickupPersonId: "pk1", pickupPersonName: "Parent", pickupRelation: "Father", pickupMobile: "9000", isOneTimePickup: false, oneTimeNote: "", guardianPhoneConfirmed: true, approvedByUid: OWNER_UID, approvedByName: "Principal", markedHalfDayAttendance: false, attendanceNote: "", createdByUid: uid, createdByName: "Gate", createdAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: () => ({ reason: "Changed" }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // visitorEntries
  await verifyMatrix({
    name: "visitorEntries",
    moduleKey: "gate",
    docPath: (id) => `organisations/${ORG_ID}/visitorEntries/${id}`,
    seedDoc: (uid) => ({ schoolId: SCHOOL_1, dateIso: todayIso, visitorName: "Visitor A", mobile: "9000", purpose: "Parent inquiry", whomToMeet: "Principal", timeIn: "10:00 AM", timeOut: "", status: "IN", photoBase64: "", recordedByUid: uid, recordedByName: "Gate", signedOutByUid: "", signedOutByName: "", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeCreate: (uid) => ({ schoolId: SCHOOL_1, dateIso: todayIso, visitorName: "Visitor A", mobile: "9000", purpose: "Parent inquiry", whomToMeet: "Principal", timeIn: "10:00 AM", timeOut: "", status: "IN", photoBase64: "", recordedByUid: uid, recordedByName: "Gate", signedOutByUid: "", signedOutByName: "", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts }),
    makeUpdate: (uid) => ({ status: "OUT", timeOut: "10:30 AM", signedOutByUid: uid, signedOutByName: "Gate", updatedAtMs: 2000, updatedAt: ts }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: false, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  // App Owner remote ads config + server-only lock collections
  const appOwnerDb = testEnv.authenticatedContext("app_owner_uid", { email: APP_OWNER_EMAIL, email_verified: true }).firestore();
  const actors = actorDbs();
  await expectBool(actors.OUTSIDER.db.doc("appConfig/adsConfig").get(), true, "adsConfig signed-in get");
  await expectBool(actors.OWNER.db.doc("appConfig/adsConfig").update({ globalEnabled: false }), false, "adsConfig org-owner write deny");
  await expectBool(appOwnerDb.doc("appConfig/adsConfig").update({ globalEnabled: false }), true, "adsConfig App Owner write allow");
  await expectBool(appOwnerDb.doc("subscriptionPurchaseLocks/x").set({ a: 1 }), false, "server-only subscriptionPurchaseLocks deny");
  await expectBool(appOwnerDb.doc("rewardedAdNonces/x").set({ a: 1 }), false, "server-only rewardedAdNonces deny");
  await expectBool(appOwnerDb.doc("rewardedAdTransactions/x").set({ a: 1 }), false, "server-only rewardedAdTransactions deny");

  // Task N5: renameAliases on schools (Owner only) & student ARCHIVED status (Owner only)
  const schoolPath = `organisations/${ORG_ID}/schools/${SCHOOL_1}`;
  const n5AliasesPayload = [
    { id: "cls_1", targetType: "CLASS", schoolId: SCHOOL_1, oldName: "1st", newName: "Class 1", classNameScope: "", renamedAtMs: 1000, renamedByUid: OWNER_UID, renamedByName: "Owner" },
  ];
  await expectBool(
    actors.EDIT.db.doc(schoolPath).update({ renameAliases: n5AliasesPayload, updatedAt: ts }),
    false,
    "N5 non-owner settings edit cannot write renameAliases"
  );
  await expectBool(
    actors.ADMIN.db.doc(schoolPath).update({ renameAliases: n5AliasesPayload, updatedAt: ts }),
    false,
    "N5 legacy Admin cannot write renameAliases"
  );
  await expectBool(
    actors.OWNER.db.doc(schoolPath).update({ renameAliases: n5AliasesPayload, updatedAt: ts }),
    true,
    "N5 Owner can write renameAliases"
  );

  const n5StuPath = `organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_n5_01`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(n5StuPath).set({
      schoolId: SCHOOL_1, classId: "cls_1", session: "2026-2027", admNo: "N501", name: "N5 Student",
      fatherName: "Father", motherName: "Mother", dob: "2015-01-01", mobile: "9000000001",
      address: "Addr", photoBase64: "", className: "1st", section: "A", rollNo: 1,
      status: "ACTIVE", leftDate: "", leftReason: "", sample: false, createdAt: ts, updatedAt: ts,
    });
  });
  await expectBool(
    actors.EDIT.db.doc(n5StuPath).update({ status: "ARCHIVED", leftDate: todayIso, leftReason: "Test", updatedAt: ts }),
    false,
    "N5 non-owner member cannot archive student"
  );
  await expectBool(
    actors.ADMIN.db.doc(n5StuPath).update({ status: "ARCHIVED", leftDate: todayIso, leftReason: "Archived by admin", updatedAt: ts }),
    false,
    "N5 legacy Admin cannot archive student"
  );
  await expectBool(
    actors.OWNER.db.doc(n5StuPath).update({ status: "ARCHIVED", leftDate: todayIso, leftReason: "Archived by owner", updatedAt: ts }),
    true,
    "N5 Owner can archive student"
  );
  await expectBool(
    actors.EDIT.db.doc(n5StuPath).update({ status: "ACTIVE", leftDate: "", leftReason: "", updatedAt: ts }),
    false,
    "N5 non-owner member cannot restore archived student"
  );
  await expectBool(
    actors.OWNER.db.doc(n5StuPath).update({ status: "ACTIVE", leftDate: "", leftReason: "", updatedAt: ts }),
    true,
    "N5 Owner can restore archived student"
  );

  // Task 1-KH: studentInfo RBAC matrix, 12-digit Aadhaar block, and 54-key expression budget check
  await verifyMatrix({
    name: "studentInfo",
    moduleKey: "students",
    docPath: (id) => `organisations/${ORG_ID}/studentInfo/${id}`,
    seedDoc: (uid, _r, id) => ({
      studentId: id, schoolId: SCHOOL_1,
      identityIds: { gender: "MALE", aadhaarLast4: "4321", aadhaarOnFile: true, motherTongue: "Hindi" },
      updatedByUid: uid, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }),
    makeCreate: (uid, _r, id) => ({
      studentId: id, schoolId: SCHOOL_1,
      identityIds: { gender: "FEMALE", aadhaarLast4: "5678", aadhaarOnFile: true },
      categoryFacilities: { socialCategory: "OBC" },
      updatedByUid: uid, updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
    }),
    makeUpdate: (uid) => ({
      addressLocation: { district: "Jaipur", pincode: "302001" },
      updatedByUid: uid, updatedAtMs: 3000, updatedAt: ts,
    }),
    allowRead:   { OWNER: true, ADMIN: true, EDIT: true, VIEW: true, NONE: false, OUTSIDER: false },
    allowCreate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowUpdate: { OWNER: true, ADMIN: true, EDIT: true, VIEW: false, NONE: false, OUTSIDER: false },
    allowDelete: { OWNER: true, ADMIN: false, EDIT: false, VIEW: false, NONE: false, OUTSIDER: false },
  });

  const siActors = actorDbs();
  for (const r of ["OWNER", "ADMIN", "EDIT", "VIEW"]) {
    await expectBool(
      siActors[r].db.collection(`organisations/${ORG_ID}/studentInfo`).where("schoolId", "==", SCHOOL_1).limit(50).get(),
      true,
      `studentInfo scoped LIST [${r}]`
    );
  }
  for (const r of ["NONE", "OUTSIDER"]) {
    await expectBool(
      siActors[r].db.collection(`organisations/${ORG_ID}/studentInfo`).where("schoolId", "==", SCHOOL_1).limit(50).get(),
      false,
      `studentInfo scoped LIST [${r}]`
    );
  }

  const siFullPath = `organisations/${ORG_ID}/studentInfo/stu_kh_full`;
  await expectBool(
    actors.EDIT.db.doc(siFullPath).set({
      studentId: "stu_kh_full", schoolId: SCHOOL_1,
      identityIds: { aadhaarLast4: "123456789012", aadhaarOnFile: true },
      updatedByUid: EDIT_UID, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }),
    false,
    "1-KH full 12-digit Aadhaar rejected in studentInfo rules"
  );
  await expectBool(
    actors.EDIT.db.doc(siFullPath).set({
      studentId: "stu_kh_full", schoolId: SCHOOL_1,
      identityIds: {
        pen: "12345678901", apaarId: "123456789012", aadhaarLast4: "4321", aadhaarOnFile: true,
        birthRegNo: "BRN-100", gender: "FEMALE", bloodGroup: "O+", nationality: "Indian", motherTongue: "Hindi",
      },
      categoryFacilities: {
        socialCategory: "GENERAL", minorityGroup: "NONE", religion: "Hindu", bplCard: false, bplNumber: "",
        ewsEligible: false, cwsn: false, disabilityType: "", freeTextbook: true, freeUniform: true,
        freeTransportFacility: false, scholarshipType: "",
      },
      familyBank: {
        guardianName: "Ramesh Kumar", guardianRelation: "Father", parentEmail: "p@example.com",
        fatherQualification: "Graduate", fatherOccupation: "Farmer", motherQualification: "12th",
        motherOccupation: "Homemaker", annualFamilyIncome: 240000, bankAccountHolder: "Asha Kumari",
        bankName: "SBI", bankAccountNumber: "12345678901", bankIfsc: "SBIN0001234",
      },
      addressLocation: {
        villageOrWard: "Ward 4", blockOrTaluka: "Sanganer", district: "Jaipur", stateName: "Rajasthan",
        pincode: "302001", habitation: "Main Colony", permanentAddress: "House 12, Jaipur",
      },
      previousAcademic: {
        previousClass: "4", previousResult: "PASSED", previousPercentage: "88%", previousAttendanceDays: 210,
        tcNumber: "TC-12", tcDate: "2026-04-01", mediumOfInstruction: "English", streamName: "",
      },
      updatedByUid: EDIT_UID, updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
    }),
    true,
    "1-KH full 5-group 54-field studentInfo write allowed under expression budget [EDIT]"
  );
});

test("8. RULES-SLIM-3: Worst-case expression budgets (students, feeReceipts, childSummaries) + static depth & read budgets", async () => {
  const ts = pastTs(8000);
  const nowMs = Date.now() - 4000;
  await seedScopedMembers("students", { fees: "edit" });
  const actors = actorDbs();

  // 8a. Worst-case students 41-field create & >20-field full update (incl. all transport & optional fields)
  const fullStudentUpdate = {
    classId: "cls_6",
    session: "2026-2027",
    admNo: "ADM-FULL-01",
    name: "Full Budget Student",
    fatherName: "Father Full",
    motherName: "Mother Full",
    dob: "2015-03-15",
    mobile: "9111111111",
    secondMobile: "9222222222",
    address: "42 Campus Road, Sector 4, Jaipur",
    photoBase64: "dGVzdA==",
    className: "6",
    section: "B",
    rollNo: 12,
    admissionDate: "2026-04-01",
    previousSchool: "Previous Academy",
    siblingGroupId: "sib_grp_01",
    sample: false,
    usesTransport: true,
    transportRouteId: "route_1",
    transportRouteName: "North Route",
    transportStopId: "stop_1",
    transportStopName: "Main Gate",
    transportTripType: "BOTH_WAYS",
    transportMonthlyAmount: 1200,
    transportStartMonth: "2026-04",
    transportEndMonth: "2027-03",
    transportFeeOverridden: true,
    transportOverrideRemark: "Approved sibling transport rate",
    transportPriorMonthlyAmount: 1500,
    transportFeeEffectiveFromMonth: "2026-05",
    updatedAt: ts,
  };
  assert.ok(Object.keys(fullStudentUpdate).length > 20, "fullStudentUpdate must exceed 20 keys");

  const fullStudentCreatePath = `organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_budget_full`;
  await expectBool(
    actors.OWNER.db.doc(fullStudentCreatePath).set({
      schoolId: SCHOOL_1,
      createdAt: ts,
      ...fullStudentUpdate,
      status: "ACTIVE",
      leftDate: "",
      leftReason: "",
      leftTcNumber: "",
      leftTcIssuedAtMs: 0,
      leftBy: "",
      leavingInProgress: false,
      transportHistorySnapshot: "",
      leavingHistoryJson: "",
    }),
    true,
    "RULES-SLIM-3 students 41-field create allowed under expression budget [OWNER]"
  );

  const seedStuPath = `organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_seed`;
  await expectBool(
    actors.OWNER.db.doc(seedStuPath).update(fullStudentUpdate),
    true,
    "RULES-SLIM-3 students >20-field full update allowed [OWNER]"
  );
  await expectBool(
    actors.ADMIN.db.doc(seedStuPath).update({ ...fullStudentUpdate, name: "Full Budget Student Admin" }),
    true,
    "RULES-SLIM-3 students >20-field full update allowed [ADMIN]"
  );
  await expectBool(
    actors.EDIT.db.doc(seedStuPath).update({ ...fullStudentUpdate, name: "Full Budget Student Edit" }),
    true,
    "RULES-SLIM-3 students >20-field full update allowed [EDIT]"
  );
  await expectBool(
    actors.OWNER.db.doc(seedStuPath).update({
      ...fullStudentUpdate,
      status: "ARCHIVED",
      leftDate: "2026-06-01",
      leftReason: "Transferred",
    }),
    true,
    "RULES-SLIM-3 students >20-field full update + ARCHIVED allowed [OWNER]"
  );

  // 8b. Worst-case feeReceipts create with full policySnapshot + >20% Owner-approved concession
  const makeFullReceipt = (uid, name, apprUid, apprName, seq) => ({
    schoolId: SCHOOL_1,
    session: "2026-2027",
    receiptNumber: `RCP-2627-A1-${String(seq).padStart(4, "0")}`,
    deviceNodeCode: "A1",
    sequenceNo: seq,
    receiptDateIso: "2026-04-10",
    studentId: "stu_seed",
    studentName: "Seed Student",
    studentAdmNo: "ADM001",
    fatherName: "Parent Name",
    className: "5",
    section: "A",
    rollNo: 1,
    lineItems: [
      {
        lineId: "APR_TUITION",
        lineType: "GRID_CELL",
        monthCode: "APR",
        headKey: "TUITION",
        title: "Tuition",
        quantity: 1,
        unitPrice: 1000,
        lineGrossAmount: 1000,
        concessionAllocated: 300,
        netPayableOnLine: 700,
        paidAllocated: 700,
        balanceDueAfterLine: 0,
      },
    ],
    totalBeforeConcession: 1000,
    concessionMode: "RUPEES",
    concessionScope: "WHOLE_RECEIPT",
    concessionTargetLineId: "",
    concessionInputValue: 300,
    concessionAmount: 300,
    concessionRemark: "30% Owner-approved scholarship",
    concessionGivenByUid: uid,
    concessionGivenByName: name,
    concessionApprovedByAdminUid: apprUid,
    concessionApprovedByAdminName: apprName,
    netPayableAmount: 700,
    amountPaid: 700,
    balanceDueOnReceipt: 0,
    paymentMode: "UPI",
    paymentNote: "UTR-998877",
    status: "ISSUED",
    receivedByUid: uid,
    receivedByName: name,
    issuedAtMs: nowMs,
    cancelledAtMs: 0,
    cancelledByUid: "",
    cancelledByName: "",
    cancelReason: "",
    policySnapshot: {
      policyVersion: 1,
      policyEffectiveFromIso: "2026-04-01",
      basePaise: 100000,
      siblingDiscountPaise: 5000,
      concessionPaise: 30000,
      concessionTypeId: "scholarship_merit",
      concessionTypeName: "Merit Scholarship",
      lateFineComputedPaise: 5000,
      lateFineChargedPaise: 0,
      lateFineWaivedPaise: 5000,
      lateFineWaiveReason: "First-time waiver",
      lateFineWaivedByUid: OWNER_UID,
      lateFineWaivedByName: "Owner",
      oneTimeHeadIds: ["adm_fee", "id_card"],
      oneTimeTotalPaise: 25000,
      refundableCautionPaise: 10000,
      installmentPlanId: "quarterly_4",
    },
    createdAt: ts,
    updatedAt: ts,
  });

  await expectBool(
    actors.OWNER.db.doc(`organisations/${ORG_ID}/feeReceipts/rcpt_budget_owner`).set(
      makeFullReceipt(OWNER_UID, "Owner", OWNER_UID, "Owner", 101)
    ),
    true,
    "RULES-SLIM-3 feeReceipts create with full policySnapshot + >20% concession [OWNER]"
  );
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/feeReceipts/rcpt_budget_edit_ok`).set(
      makeFullReceipt(EDIT_UID, "Clerk", OWNER_UID, "Owner", 102)
    ),
    true,
    "RULES-SLIM-3 feeReceipts create with full policySnapshot + >20% Owner-approved concession [EDIT]"
  );
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/feeReceipts/rcpt_budget_edit_deny`).set(
      makeFullReceipt(EDIT_UID, "Clerk", "", "", 103)
    ),
    false,
    "RULES-SLIM-3 feeReceipts create with unapproved >20% concession denied [EDIT]"
  );

  // 8c. Worst-case childSummaries create + update with ALL M8 + M9 optional fields at max caps
  const maxSummaryPayload = {
    schemaVersion: 1,
    orgId: ORG_ID,
    childKey: "child_budget_max",
    schoolId: SCHOOL_1,
    schoolDisplayName: "Equivalence School",
    childName: "Aarav Sharma",
    className: "5",
    section: "A",
    rollNo: 1,
    photoUrl: "https://example.com/photos/aarav.jpg",
    lastLinkCode: "ABCD1234",
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: ["parent_1", "parent_2", "parent_3", "parent_4"],
    updatedAtMs: nowMs,
    publishedAtMs: nowMs,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    attendance: {
      monthIso: "2026-04",
      present: 22,
      absent: 2,
      leave: 1,
      recentDays: Array.from({ length: 31 }, (_, i) => ({ d: i + 1, s: "P" })),
    },
    fees: {
      totalDue: 2400,
      nextDueDate: "2026-05-10",
      lastReceipts: Array.from({ length: 10 }, (_, i) => ({
        receiptNo: `RCP-${i + 1}`,
        date: "2026-04-01",
        amount: 500,
        mode: "CASH",
      })),
      pendingMonths: Array.from({ length: 18 }, (_, i) => `2026-${String((i % 12) + 1).padStart(2, "0")}`),
      lateFinePaise: 5000,
      nextInstallmentDueDate: "2026-05-10",
      nextInstallmentAmountPaise: 240000,
      installments: Array.from({ length: 12 }, (_, i) => ({ idx: i + 1, duePaise: 20000 })),
      policyNote: "Pay by 10th to avoid late fine",
    },
    results: Array.from({ length: 5 }, (_, i) => ({ exam: `Exam ${i + 1}`, pct: 90 })),
    notices: Array.from({ length: 10 }, (_, i) => ({ title: `Notice ${i + 1}` })),
    diary: Array.from({ length: 10 }, (_, i) => ({ subject: `Subject ${i + 1}`, hw: "Read ch 1" })),
    nextEvent: { title: "PTM", date: "2026-05-05", note: "9:00 AM" },
    transport: { route: "North Route", stop: "Main Gate", timing: "07:30 AM" },
    curriculum: Array.from({ length: 12 }, (_, i) => ({
      subject: `Subject ${i + 1}`,
      completedChapters: 6,
      totalChapters: 12,
      percentDone: 50,
      nextChapterTitle: `Chapter ${i + 1} Fractions & Geometry`,
      nextPlannedEnd: "2026-12-20",
    })),
    library: {
      openLoans: Array.from({ length: 5 }, (_, i) => ({
        title: `Library Book Title ${i + 1}`,
        dueDate: "2026-12-18",
        overdue: i === 0,
      })),
      openCount: 6,
      overdueCount: 1,
      pendingFinePaise: 1500,
    },
  };
  await expectBool(
    actors.OWNER.db.doc(`organisations/${ORG_ID}/childSummaries/child_budget_max`).set(maxSummaryPayload),
    true,
    "M9 childSummaries create with ALL M8+M9 optional fields at max caps allowed [OWNER]"
  );
  await expectBool(
    actors.OWNER.db.doc(`organisations/${ORG_ID}/childSummaries/child_budget_max`).set({
      ...maxSummaryPayload,
      updatedAtMs: nowMs + 1000,
      publishedAtMs: nowMs + 1000,
      summaryHash: "fedcba9876543210fedcba9876543210",
    }),
    true,
    "M9 childSummaries update with ALL M8+M9 optional fields at max caps allowed [OWNER]"
  );
  // Also verify worst-case deepest x6 branch (non-Teacher Academic Manager with teachers:edit)
  await seedScopedMembers("teachers");
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/childSummaries/child_budget_mgr`).set({
      ...maxSummaryPayload,
      childKey: "child_budget_mgr",
    }),
    true,
    "M9 childSummaries create with ALL M8+M9 optional fields at max caps allowed [ACADEMIC_MANAGER]"
  );
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/childSummaries/child_budget_mgr`).set({
      ...maxSummaryPayload,
      childKey: "child_budget_mgr",
      updatedAtMs: nowMs + 2000,
      publishedAtMs: nowMs + 2000,
      summaryHash: "abcdef0123456789abcdef0123456789",
    }),
    true,
    "M9 childSummaries update with ALL M8+M9 optional fields at max caps allowed [ACADEMIC_MANAGER]"
  );

  // 8c2. Worst-case M10 busSummaries create & update at maximum caps (2 routes, 40 stops, 60 students, vehicleChecks, lastLinkCode, 2 drivers)
  await seedScopedMembers("transport");
  const maxBusPayload = {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Budget Test School",
    busKey: "bus_budget_max",
    busName: "Budget Express 01",
    busNumber: "UP32 AB 9999",
    driverUids: [],
    status: "ACTIVE",
    updatedAtMs: nowMs,
    publishedAtMs: nowMs,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    vehicleChecks: {
      insuranceExpiry: "2027-03-31",
      fitnessExpiry: "2027-06-30",
      pucExpiry: "2027-01-15",
      permitExpiry: "2028-03-31",
    },
    routes: [
      {
        routeName: "Morning Route Max",
        shift: "MORNING",
        stops: Array.from({ length: 40 }, (_, i) => ({
          order: i + 1,
          stopName: `Stop ${i + 1}`,
          plannedTime: "07:30",
          students: i === 0
            ? Array.from({ length: 60 }, (_, j) => ({
                childKey: `stu_${j + 1}`,
                childName: `Student ${j + 1}`,
                className: "5",
                section: "A",
                rollNo: j + 1,
                photoUrl: "https://cdn.example.com/s.jpg",
                guardianCount: 2,
              }))
            : [],
        })),
      },
      {
        routeName: "Evening Route Max",
        shift: "EVENING",
        stops: [],
      },
    ],
  };
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/busSummaries/bus_budget_max`).set(maxBusPayload),
    true,
    "M10 busSummaries create at max caps allowed [TRANSPORT_EDIT]"
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/busSummaries/bus_budget_max`).set({
      ...maxBusPayload,
      driverUids: ["drv_budget_1", "drv_budget_2"],
      lastLinkCode: "M10BUDGT",
    });
  });
  await expectBool(
    actors.EDIT.db.doc(`organisations/${ORG_ID}/busSummaries/bus_budget_max`).set({
      ...maxBusPayload,
      driverUids: ["drv_budget_1", "drv_budget_2"],
      lastLinkCode: "M10BUDGT",
      updatedAtMs: nowMs + 1000,
      publishedAtMs: nowMs + 1000,
      summaryHash: "fedcba9876543210fedcba9876543210",
    }),
    true,
    "M10 busSummaries update at max caps allowed [TRANSPORT_EDIT]"
  );

  // 8d. Programmatic static assertions: call-chain depth <= 20 and worst-case distinct Firestore reads <= 10
  const rulesSrc = fs.readFileSync(RULES_PATH, "utf8");
  const fns = new Map();
  const fnRe = /^[ \t]*function\s+(\w+)\s*\([^)]*\)\s*\{/gm;
  let fm;
  while ((fm = fnRe.exec(rulesSrc)) !== null) {
    let braceDepth = 0;
    let idx = rulesSrc.indexOf("{", fm.index);
    const bodyStart = idx + 1;
    for (; idx < rulesSrc.length; idx++) {
      if (rulesSrc[idx] === "{") braceDepth++;
      else if (rulesSrc[idx] === "}") {
        braceDepth--;
        if (braceDepth === 0) break;
      }
    }
    fns.set(fm[1], rulesSrc.slice(bodyStart, idx));
  }

  const fnCalls = new Map();
  for (const [name, body] of fns) {
    const called = new Set();
    const callRe = /(?<![.\w])([a-zA-Z_]\w*)\s*\(/g;
    let cm;
    while ((cm = callRe.exec(body)) !== null) {
      if (fns.has(cm[1]) && cm[1] !== name) called.add(cm[1]);
    }
    fnCalls.set(name, [...called]);
  }

  const depthMemo = new Map();
  function calcDepth(name, visiting = new Set()) {
    if (depthMemo.has(name)) return depthMemo.get(name);
    assert.ok(!visiting.has(name), `Cycle detected in rules call graph at ${name}`);
    visiting.add(name);
    let maxChild = 0;
    for (const callee of fnCalls.get(name) || []) {
      maxChild = Math.max(maxChild, calcDepth(callee, visiting));
    }
    visiting.delete(name);
    const total = 1 + maxChild;
    depthMemo.set(name, total);
    return total;
  }

  let maxStaticDepth = 0;
  for (const name of fns.keys()) {
    maxStaticDepth = Math.max(maxStaticDepth, calcDepth(name));
  }
  assert.ok(
    maxStaticDepth <= 20,
    `Static function call-chain depth ${maxStaticDepth} exceeds Firebase limit of 20`
  );

  // Collect Firestore read operations (exclude map.get(...) by requiring non-dot prefix)
  const fsReadRe = /(?<![.\w])(get|exists|getAfter|existsAfter)\s*\(([^()]+(?:\([^()]*\)[^()]*)*)\)/g;
  const directReads = new Map();
  for (const [name, body] of fns) {
    const paths = new Set();
    let rm;
    while ((rm = fsReadRe.exec(body)) !== null) {
      paths.add(rm[2].trim());
    }
    directReads.set(name, paths);
  }
  const readsMemo = new Map();
  function collectReads(name, seen = new Set()) {
    if (readsMemo.has(name)) return readsMemo.get(name);
    if (seen.has(name)) return new Set();
    seen.add(name);
    const out = new Set(directReads.get(name) || []);
    for (const callee of fnCalls.get(name) || []) {
      for (const p of collectReads(callee, seen)) out.add(p);
    }
    seen.delete(name);
    readsMemo.set(name, out);
    return out;
  }

  const allowRe = /allow\s+[^:]+:\s*if\s+([\s\S]*?);/g;
  let am;
  let worstDistinctReads = 0;
  while ((am = allowRe.exec(rulesSrc)) !== null) {
    const expr = am[1];
    const distinctPaths = new Set();
    let cm;
    const callRe = /(?<![.\w])([a-zA-Z_]\w*)\s*\(/g;
    while ((cm = callRe.exec(expr)) !== null) {
      if (fns.has(cm[1])) {
        for (const p of collectReads(cm[1])) distinctPaths.add(p);
      }
    }
    let rm;
    while ((rm = fsReadRe.exec(expr)) !== null) {
      distinctPaths.add(rm[2].trim());
    }
    worstDistinctReads = Math.max(worstDistinctReads, distinctPaths.size);
  }
  assert.ok(
    worstDistinctReads <= 10,
    `Worst-case distinct Firestore reads per allow rule (${worstDistinctReads}) exceeds single-doc budget of 10`
  );
});


