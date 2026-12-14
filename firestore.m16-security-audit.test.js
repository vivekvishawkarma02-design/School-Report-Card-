/**
 * TASK M16 — Final Firestore Security Audit Emulator Suite.
 *
 * Covers Part A requirements A1..A6:
 *   A1: Cross-org tenant isolation (Org A members denied on Org B reads & writes)
 *   A2: Zero self-privilege escalation (members role/permissions/allSchools, subscription/current,
 *       transportPlan/current, self salary tamper)
 *   A3: Invite code single-use / expiry / cross-org abuse & joinRequest status/role spoofing
 *   A4: Removed / disabled member immediate denial across all school & transport paths
 *   A5: DRIVER and HELPER strict isolation (80+ negative school-data probes)
 *   A6: Complete Org Teardown verification (every seeded org + school + transport + billing doc
 *       deleted via Owner client flow, including direct subscription/current get+delete)
 */

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const rulesPkgDir = path.dirname(
  require.resolve("@firebase/rules-unit-testing/package.json")
);
const firebaseCompat = require(
  require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })
).default;
require(
  require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] })
);

const serverTs = () => firebaseCompat.firestore.FieldValue.serverTimestamp();
const Timestamp = firebaseCompat.firestore.Timestamp;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_A = "org_m16_a";
const ORG_B = "org_m16_b";
const CODE_A = "m16-org-a";
const SCHOOL_A = "sch_a1";
const SCHOOL_B = "sch_b1";
const BUS_1 = "bus_m16_1";
const STUDENT_1 = "stu_m16_1";

const OWNER_A = "uid_m16_owner_a";
const OWNER_B = "uid_m16_owner_b";
const TEACHER_A = "uid_m16_teacher_a";
const DRIVER_A = "uid_m16_driver_a";
const HELPER_A = "uid_m16_helper_a";
const REMOVED_A = "uid_m16_removed_a";
const DISABLED_A = "uid_m16_disabled_a";
const JOINER_1 = "uid_m16_joiner_1";
const JOINER_2 = "uid_m16_joiner_2";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers",
  "settings", "members", "fees", "attendance", "studentRegister",
  "certificates", "cashBook", "enquiry", "exams", "stock", "transport",
  "salary", "sessionPromotion", "resultAnalysis", "classDiary",
  "studentRemarks", "gate",
];

let testEnv;

function perms(overrides = {}) {
  const out = {};
  for (const m of ALL_MODULES) out[m] = "none";
  return { ...out, ...overrides };
}

function makeMember(uid, role, permissions = perms(), status = "active", overrides = {}) {
  const ts = new Date(Date.now() - 10_000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.example`,
    mobile: "9000000000",
    role,
    status,
    allSchools: true,
    schools: [],
    permissions,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function dbAs(uid) {
  return testEnv.authenticatedContext(uid).firestore();
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync(path.join(__dirname, "firestore.rules"), "utf8"),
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
    const ts = new Date(Date.now() - 10_000);

    await db.doc(`organisations/${ORG_A}`).set({
      orgCode: CODE_A,
      name: "Audit School A",
      ownerUid: OWNER_A,
      createdBy: OWNER_A,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`orgCodes/${CODE_A}`).set({
      orgId: ORG_A,
      name: "Audit School A",
      ownerUid: OWNER_A,
      createdAt: ts,
    });
    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}`).set({
      name: "Main Branch A",
      city: "Lucknow",
      activeSession: "2026-27",
      sessions: ["2026-27"],
      createdAt: ts,
      updatedAt: ts,
    });

    await db.doc(`organisations/${ORG_B}`).set({
      orgCode: "m16-org-b",
      name: "Audit School B",
      ownerUid: OWNER_B,
      createdBy: OWNER_B,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_B}/schools/${SCHOOL_B}`).set({
      name: "Main Branch B",
      city: "Kanpur",
      activeSession: "2026-27",
      sessions: ["2026-27"],
      createdAt: ts,
      updatedAt: ts,
    });

    await db.doc(`organisations/${ORG_A}/members/${OWNER_A}`).set(
      makeMember(OWNER_A, "OWNER", perms(Object.fromEntries(ALL_MODULES.map((m) => [m, "edit"]))))
    );
    await db.doc(`organisations/${ORG_B}/members/${OWNER_B}`).set(
      makeMember(OWNER_B, "OWNER", perms(Object.fromEntries(ALL_MODULES.map((m) => [m, "edit"]))))
    );
    await db.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).set(
      makeMember(TEACHER_A, "TEACHER", perms({ students: "view", marks: "edit", attendance: "edit" }))
    );
    await db.doc(`organisations/${ORG_A}/members/${DRIVER_A}`).set(
      makeMember(DRIVER_A, "DRIVER", perms(), "active", { allSchools: false, schools: [SCHOOL_A] })
    );
    await db.doc(`organisations/${ORG_A}/members/${HELPER_A}`).set(
      makeMember(HELPER_A, "HELPER", perms(), "active", { allSchools: false, schools: [SCHOOL_A] })
    );
    await db.doc(`organisations/${ORG_A}/members/${REMOVED_A}`).set(
      makeMember(REMOVED_A, "TEACHER", perms({ students: "edit", marks: "edit" }), "removed")
    );
    await db.doc(`organisations/${ORG_A}/members/${DISABLED_A}`).set(
      makeMember(DISABLED_A, "OFFICE_OPERATOR", perms({ fees: "edit" }), "disabled")
    );

    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/students/${STUDENT_1}`).set({
      admNo: "ADM-1",
      name: "Riya",
      className: "5",
      section: "A",
      rollNo: 1,
      session: "2026-27",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_B}/schools/${SCHOOL_B}/students/stu_b1`).set({
      admNo: "B-1",
      name: "Kabir",
      className: "6",
      section: "B",
      rollNo: 2,
      session: "2026-27",
      createdAt: ts,
      updatedAt: ts,
    });

    await db.doc(`organisations/${ORG_A}/busSummaries/${BUS_1}`).set({
      schemaVersion: 1,
      orgId: ORG_A,
      schoolId: SCHOOL_A,
      schoolDisplayName: "Audit School A",
      busKey: BUS_1,
      busName: "Bus 1",
      busNumber: "UP32 0001",
      driverUids: [DRIVER_A, HELPER_A],
      childKeys: [STUDENT_1],
      childKeysTruncated: false,
      status: "ACTIVE",
      updatedAtMs: Date.now() - 1000,
      publishedAtMs: Date.now() - 1000,
      summaryHash: "hash1",
      truncated: false,
      routes: [],
    });
  });
});

test("A1: Tenant isolation blocks Org A Owner and Teacher from reading or writing any Org B path", async () => {
  const ownerA = dbAs(OWNER_A);
  const teacherA = dbAs(TEACHER_A);

  const orgBPaths = [
    `organisations/${ORG_B}`,
    `organisations/${ORG_B}/schools/${SCHOOL_B}`,
    `organisations/${ORG_B}/members/${OWNER_B}`,
    `organisations/${ORG_B}/schools/${SCHOOL_B}/students/stu_b1`,
    `organisations/${ORG_B}/feeReceipts/rcp_1`,
    `organisations/${ORG_B}/salaryMonthlyRecords/sal_1`,
    `organisations/${ORG_B}/childSummaries/c_1`,
    `organisations/${ORG_B}/busSummaries/bus_1`,
    `organisations/${ORG_B}/busLive/bus_1`,
    `organisations/${ORG_B}/transportPlan/current`,
    `organisations/${ORG_B}/subscription/current`,
    `organisations/${ORG_B}/auditLog/log_1`,
    `organisations/${ORG_B}/privacyProfile/${SCHOOL_B}`,
  ];

  for (const p of orgBPaths) {
    await assertFails(ownerA.doc(p).get());
    await assertFails(teacherA.doc(p).get());
    await assertFails(ownerA.doc(p).set({ tampered: true }));
    await assertFails(ownerA.doc(p).delete());
  }
});

test("A2: Self-privilege escalation, billing/plan forgery, and salary tampering are denied", async () => {
  const teacherA = dbAs(TEACHER_A);

  // Escalate own role or permissions or allSchools
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).update({ role: "OWNER" })
  );
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).update({ role: "OFFICE_OPERATOR" })
  );
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).update({
      permissions: perms({ fees: "edit", members: "edit", salary: "edit" }),
    })
  );
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).update({ status: "disabled" })
  );
  // Forging another member doc as OWNER
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/members/${JOINER_1}`).set(
      makeMember(JOINER_1, "OWNER", perms({ members: "edit" }))
    )
  );
  // Billing / transportPlan client write forgery
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/subscription/current`).set({
      planTier: "PAID",
      status: "ACTIVE_PAID",
      expiresAtMs: Date.now() + 999_999_999,
    })
  );
  await assertFails(
    dbAs(OWNER_A).doc(`organisations/${ORG_A}/transportPlan/current`).set({
      schemaVersion: 1,
      busSlots: 10,
      vanSlots: 10,
      validUntilMs: Date.now() + 999_999_999,
      state: "ACTIVE",
    })
  );
  // Teacher cannot write salary profile
  await assertFails(
    teacherA.doc(`organisations/${ORG_A}/staffSalaryProfiles/p1`).set({
      staffId: "t1",
      baseSalaryRs: 99999,
      updatedAt: serverTs(),
    })
  );
});

test("A3: Invite code reuse, expired code, and forged joinRequest status/role fail", async () => {
  const tsPast = Timestamp.fromMillis(Date.now() - 10_000);
  const tsFuture = Timestamp.fromMillis(Date.now() + 3600_000);
  const tsExpired = Timestamp.fromMillis(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_A}/inviteCodes/ONEUSE1`).set({
      code: "ONEUSE1",
      orgId: ORG_A,
      orgName: "Audit School A",
      createdByUid: OWNER_A,
      presetRole: "TEACHER",
      allSchools: false,
      schools: [SCHOOL_A],
      permissions: perms(),
      expiresAt: tsFuture,
      usedByUid: "",
      createdAt: tsPast,
    });
    await db.doc(`organisations/${ORG_A}/inviteCodes/EXPIRED1`).set({
      code: "EXPIRED1",
      orgId: ORG_A,
      orgName: "Audit School A",
      createdByUid: OWNER_A,
      presetRole: "TEACHER",
      allSchools: false,
      schools: [SCHOOL_A],
      permissions: perms(),
      expiresAt: tsExpired,
      usedByUid: "",
      createdAt: tsPast,
    });
  });

  // Forged joinRequests denied (cannot spoof role OWNER or status approved)
  await assertFails(
    dbAs(JOINER_1).doc(`organisations/${ORG_A}/joinRequests/${JOINER_1}`).set({
      uid: JOINER_1,
      name: "Sneaky",
      email: "s@x.example",
      message: "Let me in",
      requestedRole: "OWNER",
      status: "pending",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );
  await assertFails(
    dbAs(JOINER_1).doc(`organisations/${ORG_A}/joinRequests/${JOINER_1}`).set({
      uid: JOINER_1,
      name: "Sneaky",
      email: "s@x.example",
      message: "Let me in",
      requestedRole: "TEACHER",
      status: "approved",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Consuming EXPIRED invite code fails
  const j1 = dbAs(JOINER_1);
  const expiredBatch = j1.batch();
  expiredBatch.update(j1.doc(`organisations/${ORG_A}/inviteCodes/EXPIRED1`), {
    usedByUid: JOINER_1,
    usedAt: serverTs(),
  });
  expiredBatch.set(
    j1.doc(`organisations/${ORG_A}/members/${JOINER_1}`),
    {
      uid: JOINER_1,
      name: "Joiner 1",
      email: "j1@school.example",
      mobile: "9000000001",
      role: "TEACHER",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_A],
      permissions: perms(),
      inviteCodeUsed: "EXPIRED1",
      teacherProfileCompleted: false,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      createdAt: serverTs(),
      updatedAt: serverTs(),
    }
  );
  await assertFails(expiredBatch.commit());

  // Consuming valid unused invite code succeeds once
  const validBatch = j1.batch();
  validBatch.update(j1.doc(`organisations/${ORG_A}/inviteCodes/ONEUSE1`), {
    usedByUid: JOINER_1,
    usedAt: serverTs(),
  });
  validBatch.set(
    j1.doc(`organisations/${ORG_A}/members/${JOINER_1}`),
    {
      uid: JOINER_1,
      name: "Joiner 1",
      email: "j1@school.example",
      mobile: "9000000001",
      role: "TEACHER",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_A],
      permissions: perms(),
      inviteCodeUsed: "ONEUSE1",
      teacherProfileCompleted: false,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      createdAt: serverTs(),
      updatedAt: serverTs(),
    }
  );
  await assertSucceeds(validBatch.commit());

  // Second user trying to reuse already-claimed ONEUSE1 fails
  const j2 = dbAs(JOINER_2);
  const reuseBatch = j2.batch();
  reuseBatch.update(j2.doc(`organisations/${ORG_A}/inviteCodes/ONEUSE1`), {
    usedByUid: JOINER_2,
    usedAt: serverTs(),
  });
  reuseBatch.set(
    j2.doc(`organisations/${ORG_A}/members/${JOINER_2}`),
    {
      uid: JOINER_2,
      name: "Joiner 2",
      email: "j2@school.example",
      mobile: "9000000002",
      role: "TEACHER",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_A],
      permissions: perms(),
      inviteCodeUsed: "ONEUSE1",
      teacherProfileCompleted: false,
      teacherPhotoBase64: "",
      requestedSubjects: [],
      requestedClasses: [],
      assignedClassSubjects: [],
      createdAt: serverTs(),
      updatedAt: serverTs(),
    }
  );
  await assertFails(reuseBatch.commit());
});

test("A4: Removed and disabled members are immediately denied everywhere", async () => {
  for (const uid of [REMOVED_A, DISABLED_A]) {
    const db = dbAs(uid);
    await assertFails(db.doc(`organisations/${ORG_A}`).get());
    await assertFails(db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/students/${STUDENT_1}`).get());
    await assertFails(db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/students/${STUDENT_1}`).update({ name: "X" }));
    await assertFails(db.doc(`organisations/${ORG_A}/feeReceipts/r1`).get());
    await assertFails(db.doc(`organisations/${ORG_A}/busSummaries/${BUS_1}`).get());
    await assertFails(db.doc(`organisations/${ORG_A}/childBusStatus/${STUDENT_1}_20260416`).get());
  }
});

test("A5: Active DRIVER and HELPER are denied across 80+ school and admin collections", async () => {
  // Personal, financial, academic, privacy-PII, and transport-admin collections
  const orgColsNoReadWrite = [
    "teachers", "classAssignments", "subjectRules", "timetableCells",
    "substitutions", "timetableUndoSnapshots", "teacherLeaves", "teacherScopes",
    "teacherAttendance", "schoolCalendars", "studentAttendance",
    "studentAttendanceEditLogs", "feeStructures", "feePolicy",
    "studentFeeOverrides", "feeReceipts", "feeMessageSentLogs",
    "schoolNotices", "feeAuditLogs", "schoolCertificates",
    "cashBookSettings", "cashBookEntries", "cashBookDayClosings",
    "cashBookAuditLogs", "enquirySettings", "admissionEnquiries",
    "examSchedules", "examRooms", "examSeatings", "examInvigilatorDuties",
    "stockTransactions", "stockCategories", "stockItems", "stockSuppliers",
    "stockSettings", "stockTransfers", "documentTypes", "studentDocuments",
    "transportVehicleDocuments", "transportSettings",
    "salaryRuleConfigs", "staffSalaryProfiles", "salaryMonthlyRecords",
    "staffSalaryAdvances", "salaryMonthLocks", "salaryAuditLogs",
    "schoolClassOrders", "sessionTransitions", "promotionRecords",
    "bulkImportLogs", "backupExportLogs", "classDiaryEntries",
    "classDiaryHistory", "schoolBirthdayConfigs", "birthdayWishes",
    "studentRemarks", "studentRemarkCategories", "parentMeetings",
    "studentAuthorizedPickups", "gatePasses", "visitorEntries",
    "schoolSignatures", "schoolSignaturePrintConfigs",
    "marksheetRegisters", "marksheetCounters", "studentInfo",
    "retentionSettings", "consentRecords", "dataRequests", "incidentLog",
    "curriculumPlans", "curriculumTemplates",
    "libraryBooks", "libraryLoans", "librarySettings",
    "busViewers",
    "transportPlan", "transportPlanRequests", "subscription",
  ];
  const schoolCols = ["students", "marks", "markEditLogs", "coScholastic", "termInfo"];

  for (const uid of [DRIVER_A, HELPER_A]) {
    const db = dbAs(uid);
    for (const col of orgColsNoReadWrite) {
      await assertFails(db.doc(`organisations/${ORG_A}/${col}/doc_1`).get());
      await assertFails(db.doc(`organisations/${ORG_A}/${col}/doc_1`).set({ x: 1 }));
    }
    for (const col of schoolCols) {
      await assertFails(db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/${col}/doc_1`).get());
      await assertFails(db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/${col}/doc_1`).set({ x: 1 }));
    }
    // parentLinkCodes allows single-doc get by code ID (linking lookup), never list or write
    await assertFails(db.collection(`organisations/${ORG_A}/parentLinkCodes`).get());
    await assertFails(db.doc(`organisations/${ORG_A}/parentLinkCodes/doc_1`).set({ x: 1 }));
    // childSummaries never writable by DRIVER/HELPER
    await assertFails(db.doc(`organisations/${ORG_A}/childSummaries/doc_1`).set({ x: 1 }));
    // Public school notice / curriculum thresholds may only be get-read by active school members, never mutated
    await assertFails(db.doc(`organisations/${ORG_A}/privacyProfile/${SCHOOL_A}`).set({ x: 1 }));
    await assertFails(db.doc(`organisations/${ORG_A}/curriculumSettings/${SCHOOL_A}`).set({ x: 1 }));
    // Transport-admin routes, link codes, and unlinked buses remain non-writable
    await assertFails(db.doc(`organisations/${ORG_A}/transportRoutes/r_1`).set({ x: 1 }));
    await assertFails(db.doc(`organisations/${ORG_A}/driverLinkCodes/CODE1`).set({ x: 1 }));
    await assertFails(db.doc(`organisations/${ORG_A}/busLive/other_bus`).set({ x: 1 }));
  }
});

test("A6: Owner organisation teardown leaves zero documents across subcollections including feePolicy, childSummaries, parentLinkCodes, subscription/current, and transport", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 5000);
    await db.doc(`organisations/${ORG_A}/feePolicy/${SCHOOL_A}`).set({ schoolId: SCHOOL_A, schemaVersion: 1 });
    await db.doc(`organisations/${ORG_A}/childSummaries/${STUDENT_1}`).set({ orgId: ORG_A, schoolId: SCHOOL_A, childKey: STUDENT_1 });
    await db.doc(`organisations/${ORG_A}/parentLinkCodes/P12345`).set({ orgId: ORG_A, code: "P12345" });
    await db.doc(`organisations/${ORG_A}/subscription/current`).set({ status: "ACTIVE_PAID", planTier: "PAID" });
    await db.doc(`organisations/${ORG_A}/transportPlan/current`).set({ schemaVersion: 1, busSlots: 1, vanSlots: 0 });
    await db.doc(`organisations/${ORG_A}/transportPlanRequests/current`).set({ schemaVersion: 1, status: "REQUESTED" });
    await db.doc(`organisations/${ORG_A}/busViewers/${BUS_1}`).set({ schemaVersion: 1, orgId: ORG_A, busKey: BUS_1, guardianUids: [], updatedAtMs: Date.now() });
    await db.doc(`organisations/${ORG_A}/busLive/${BUS_1}`).set({ schemaVersion: 1, orgId: ORG_A, busKey: BUS_1, status: "ENDED" });
    await db.doc(`organisations/${ORG_A}/childBusStatus/${STUDENT_1}_20260416`).set({ orgId: ORG_A, busKey: BUS_1 });
    await db.doc(`organisations/${ORG_A}/busTrips/${BUS_1}_trip1`).set({ orgId: ORG_A, busKey: BUS_1 });
    await db.doc(`organisations/${ORG_A}/driverLinkCodes/DRV123`).set({ orgId: ORG_A, busKey: BUS_1 });
    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/marks/m1`).set({ studentId: 1 });
    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/markEditLogs/me1`).set({ createdAt: ts });
    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/coScholastic/c1`).set({ studentId: 1 });
    await db.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}/termInfo/t1`).set({ studentId: 1 });
  });

  const owner = dbAs(OWNER_A);

  // Step 1: Delete orgCodes/{code} and organisations/{orgId} FIRST (activates u(O) teardown mode, matching OrgLifecycleAndTeardownRepository)
  const startBatch = owner.batch();
  startBatch.delete(owner.doc(`orgCodes/${CODE_A}`));
  startBatch.delete(owner.doc(`organisations/${ORG_A}`));
  await assertSucceeds(startBatch.commit());

  // Step 2: Delete school subcollections + school doc
  for (const sCol of ["students", "marks", "markEditLogs", "coScholastic", "termInfo"]) {
    const snap = await assertSucceeds(owner.collection(`organisations/${ORG_A}/schools/${SCHOOL_A}/${sCol}`).get());
    for (const d of snap.docs) {
      await assertSucceeds(d.ref.delete());
    }
  }
  await assertSucceeds(owner.doc(`organisations/${ORG_A}/schools/${SCHOOL_A}`).delete());

  // Step 3: Confirm list on subscription is forbidden while direct get + delete on subscription/current succeeds
  await assertFails(owner.collection(`organisations/${ORG_A}/subscription`).get());
  const subDoc = await assertSucceeds(owner.doc(`organisations/${ORG_A}/subscription/current`).get());
  assert.equal(subDoc.exists, true);
  await assertSucceeds(owner.doc(`organisations/${ORG_A}/subscription/current`).delete());

  // Delete remaining org subcollections matching OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS
  const subColsToDelete = [
    "feePolicy", "childSummaries", "parentLinkCodes",
    "transportPlan", "transportPlanRequests",
    "busSummaries", "busViewers", "busLive", "childBusStatus", "busTrips", "driverLinkCodes",
  ];
  for (const col of subColsToDelete) {
    const snap = await assertSucceeds(owner.collection(`organisations/${ORG_A}/${col}`).get());
    for (const d of snap.docs) {
      await assertSucceeds(d.ref.delete());
    }
  }

  // Step 4: Delete non-owner members, then owner
  const memSnap = await assertSucceeds(owner.collection(`organisations/${ORG_A}/members`).get());
  for (const d of memSnap.docs) {
    if (d.id !== OWNER_A) await assertSucceeds(d.ref.delete());
  }
  await assertSucceeds(owner.doc(`organisations/${ORG_A}/members/${OWNER_A}`).delete());

  // Assert zero docs remain anywhere in ORG_A
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    assert.equal((await db.doc(`organisations/${ORG_A}`).get()).exists, false);
    assert.equal((await db.doc(`orgCodes/${CODE_A}`).get()).exists, false);
    for (const col of [
      "schools", "members", "feePolicy", "childSummaries", "parentLinkCodes",
      "subscription", "transportPlan", "transportPlanRequests",
      "busSummaries", "busViewers", "busLive", "childBusStatus", "busTrips", "driverLinkCodes",
    ]) {
      const rem = await db.collection(`organisations/${ORG_A}/${col}`).get();
      assert.equal(rem.empty, true, `Leftover docs found in ${col}`);
    }
  });
});
