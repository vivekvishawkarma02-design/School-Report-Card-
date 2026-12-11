/**
 * TASK M6 — Privacy & DPDP Readiness Firestore Rules Emulator Test Suite.
 *
 * Verifies role matrix (OWNER, SETTINGS_ADMIN, STUDENT_STAFF, TEACHER, FEE_CLERK,
 * VIEW_ONLY, CROSS_SCHOOL, PENDING, GUARDIAN, OUTSIDER, ANON) across:
 *   - privacyProfile/{schoolId}
 *   - retentionSettings/{schoolId}
 *   - consentRecords/{studentId}
 *   - dataRequests/{requestId}
 *   - incidentLog/{incidentId}
 *   - feeReceipts/{receiptId} Owner-only anonymisation update (['studentName', 'fatherName'])
 *   - childSummaries/{childKey} Owner-only delete for student erasure
 *   - auditLog/{entryId} M6 targetTypes (privacyProfile, retentionSettings, consentRecord,
 *     dataRequest, studentErasure, incidentLog)
 */

const fs = require("node:fs");
const path = require("node:path");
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

const ORG_ID = "org_m6_dpdp";
const SCHOOL_1 = "sch_m6_1";
const SCHOOL_2 = "sch_m6_2";
const TODAY_ISO = "2026-12-10";

const UID_OWNER = "uid_m6_owner";
const UID_SETTINGS_ADMIN = "uid_m6_settings_admin";
const UID_STUDENT_STAFF = "uid_m6_student_staff";
const UID_TEACHER = "uid_m6_teacher";
const UID_FEE_CLERK = "uid_m6_fee_clerk";
const UID_VIEW_ONLY = "uid_m6_view_only";
const UID_CROSS_SCHOOL = "uid_m6_cross_school";
const UID_PENDING = "uid_m6_pending";
const UID_GUARDIAN = "uid_m6_guardian";
const UID_OUTSIDER = "uid_m6_outsider";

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

function pastTs(msAgo = 15000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

let testEnv;

function dbFor(uid) {
  if (!uid) return testEnv.unauthenticatedContext().firestore();
  return testEnv.authenticatedContext(uid, { email: `${uid}@m6.test`, email_verified: true }).firestore();
}

function validPrivacyProfile(schoolId, uid, name = "Admin") {
  const ts = pastTs();
  return {
    schoolId,
    dataControllerName: "Sunrise Public School",
    grievanceOfficerName: "Ramesh Verma",
    grievanceOfficerPhone: "+91-9876543210",
    grievanceOfficerEmail: "privacy@sunrise.edu",
    grievanceOfficerAddress: "Main Campus Office",
    grievanceOfficeHours: "Mon-Fri 9 AM - 3 PM",
    responseTimePromiseDays: 15,
    dpoName: "",
    dpoEmail: "",
    dpoPhone: "",
    noticeVersion: "1.0",
    noticeEffectiveDateIso: TODAY_ISO,
    languages: ["en", "hi"],
    noticeIntroText: "School privacy notice intro.",
    noticeRightsText: "Parents may request copy, correction or erasure.",
    noticeSharingText: "No data sold.",
    noticeSecurityText: "Role-based cloud access.",
    incidentGuidanceText: "Contain first and notify leadership.",
    categoryPurposeOverrides: {},
    requireConsentBeforeAdmissionComplete: false,
    consentPurposes: [
      { id: "p_photo", titleEn: "Photos", titleHi: "फोटो", required: false, withdrawalEffect: "PHOTO_USE" },
    ],
    updatedByUid: uid,
    updatedByName: name,
    updatedAtMs: 1765350000000,
    updatedAt: ts,
  };
}

function validRetentionSettings(schoolId, uid, name = "Admin") {
  const ts = pastTs();
  return {
    schoolId,
    rules: {
      STUDENT_BASIC: { action: "KEEP", afterYears: 0, enabled: false },
      FEE_RECEIPTS: { action: "KEEP", afterYears: 0, enabled: false },
    },
    updatedByUid: uid,
    updatedByName: name,
    updatedAtMs: 1765350000000,
    updatedAt: ts,
  };
}

function validConsentRecord(schoolId, studentId, uid, name = "Staff") {
  const ts = pastTs();
  return {
    schoolId,
    studentId,
    entries: {
      p_photo: {
        status: "GIVEN",
        givenDateIso: TODAY_ISO,
        channel: "PAPER_FORM",
        guardianName: "Rajesh Sharma",
        noteShort: "Signed form #12",
      },
    },
    updatedByUid: uid,
    updatedByName: name,
    updatedAtMs: 1765350000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDataRequest(schoolId, uid, name = "Admin") {
  const ts = pastTs();
  return {
    schoolId,
    type: "ACCESS_COPY",
    studentId: "stu_1",
    studentDisplayName: "Aarav Sharma",
    requestedByName: "Rajesh Sharma",
    requestedByRelation: "Father",
    receivedDateIso: TODAY_ISO,
    channel: "PAPER_FORM",
    details: "Requested full data copy for records.",
    dueDateIso: "2026-12-25",
    status: "OPEN",
    resolutionNote: "",
    handledByUid: uid,
    handledByName: name,
    closedDateIso: "",
    updatedAtMs: 1765350000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validIncidentLog(schoolId, uid, name = "Admin") {
  const ts = pastTs();
  return {
    schoolId,
    discoveredDateIso: TODAY_ISO,
    whatHappened: "Printed class register misplaced briefly and recovered.",
    affectedCategories: ["STUDENT_BASIC"],
    approxStudentCount: 35,
    containmentSteps: "Recovered sheet and locked register cabinet.",
    reportedToAuthority: false,
    authorityReportedDateIso: "",
    reportedToParents: false,
    parentsReportedDateIso: "",
    status: "CONTAINED",
    updatedByUid: uid,
    updatedByName: name,
    updatedAtMs: 1765350000000,
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedM6World() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const org = db.collection("organisations").doc(ORG_ID);
    const ts = pastTs(30000);

    await org.set({
      name: "M6 Test Org", code: "m6-test", ownerUid: UID_OWNER,
      contactMobile: "9000000000", contactEmail: "owner@m6.test",
      settings: { currentSession: "2026-2027", sessionsCsv: "2026-2027", passPercent: 33, showPhotoAndAdmOnAnnual: true, showClassRank: false, lastBackupEpochMs: 0 },
      createdAt: ts, updatedAt: ts,
    });

    const mkMember = (uid, role, p, { allSchools = false, schools = [SCHOOL_1], status = "active" } = {}) => ({
      uid, name: uid, email: `${uid}@m6.test`, mobile: "9000000000",
      role, status, allSchools, schools: allSchools ? [] : schools, permissions: p,
      teacherProfileCompleted: true, teacherPhotoBase64: "",
      requestedSubjects: [], requestedClasses: [], assignedClassSubjects: [],
      lastActiveAt: ts, createdAt: ts, updatedAt: ts,
    });

    await org.collection("members").doc(UID_OWNER).set(mkMember(UID_OWNER, "OWNER", perms({}, "edit"), { allSchools: true }));
    await org.collection("members").doc(UID_SETTINGS_ADMIN).set(mkMember(UID_SETTINGS_ADMIN, "ADMIN", perms({ settings: "edit" }), { schools: [SCHOOL_1] }));
    await org.collection("members").doc(UID_STUDENT_STAFF).set(mkMember(UID_STUDENT_STAFF, "OFFICE_OPERATOR", perms({ students: "edit", studentRegister: "edit" }), { schools: [SCHOOL_1] }));
    await org.collection("members").doc(UID_TEACHER).set(mkMember(UID_TEACHER, "TEACHER", perms({ marks: "edit", attendance: "view" }), { schools: [SCHOOL_1] }));
    await org.collection("members").doc(UID_FEE_CLERK).set(mkMember(UID_FEE_CLERK, "OFFICE_OPERATOR", perms({ fees: "edit" }), { schools: [SCHOOL_1] }));
    await org.collection("members").doc(UID_VIEW_ONLY).set(mkMember(UID_VIEW_ONLY, "OFFICE_OPERATOR", perms({ students: "view", settings: "view" }), { schools: [SCHOOL_1] }));
    await org.collection("members").doc(UID_CROSS_SCHOOL).set(mkMember(UID_CROSS_SCHOOL, "ADMIN", perms({ settings: "edit", students: "edit", studentRegister: "edit" }), { schools: [SCHOOL_2] }));
    await org.collection("members").doc(UID_PENDING).set(mkMember(UID_PENDING, "ADMIN", perms({}, "edit"), { allSchools: true, status: "pending" }));

    await org.collection("privacyProfile").doc(SCHOOL_1).set(validPrivacyProfile(SCHOOL_1, UID_OWNER, "Owner"));
    await org.collection("retentionSettings").doc(SCHOOL_1).set(validRetentionSettings(SCHOOL_1, UID_OWNER, "Owner"));
    await org.collection("consentRecords").doc("stu_1").set(validConsentRecord(SCHOOL_1, "stu_1", UID_OWNER, "Owner"));
    await org.collection("dataRequests").doc("req_1").set(validDataRequest(SCHOOL_1, UID_OWNER, "Owner"));
    await org.collection("incidentLog").doc("inc_1").set(validIncidentLog(SCHOOL_1, UID_OWNER, "Owner"));

    await org.collection("feeReceipts").doc("rcpt_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", receiptNumber: "R001", deviceNodeCode: "D1", sequenceNo: 1,
      receiptDateIso: TODAY_ISO, studentId: "stu_1", studentName: "Aarav Sharma", studentAdmNo: "A1",
      fatherName: "Rajesh Sharma", className: "5", section: "A", rollNo: 1,
      lineItems: [{ id: "l1", amount: 1500 }], totalBeforeConcession: 1500,
      concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT", concessionTargetLineId: "",
      concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
      concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "", concessionApprovedByAdminName: "",
      netPayableAmount: 1500, amountPaid: 1500, balanceDueOnReceipt: 0,
      paymentMode: "CASH", paymentNote: "", status: "ISSUED",
      receivedByUid: UID_OWNER, receivedByName: "Owner", issuedAtMs: 1000,
      cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
      createdAt: ts, updatedAt: ts,
    });

    await org.collection("childSummaries").doc("stu_1").set({
      schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Sunrise",
      childKey: "stu_1", childName: "Aarav Sharma", className: "5", section: "A", rollNo: 1,
      status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [UID_GUARDIAN],
      updatedAtMs: Date.now() - 5000, summaryHash: "0123456789abcdef", truncated: false,
      attendance: {}, fees: {}, results: [], notices: [], diary: [],
    });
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
  await seedM6World();
});

test("M6-01: privacyProfile RBAC — school members can read, Owner/Settings-Edit can write, guardians/outsiders/cross-school denied", async () => {
  const pathStr = `organisations/${ORG_ID}/privacyProfile/${SCHOOL_1}`;

  // Active school members can read their own school's privacyProfile
  for (const uid of [UID_OWNER, UID_SETTINGS_ADMIN, UID_STUDENT_STAFF, UID_TEACHER, UID_FEE_CLERK, UID_VIEW_ONLY]) {
    await assertSucceeds(dbFor(uid).doc(pathStr).get());
  }
  // Cross-school, pending, guardian, outsider, anon cannot read
  for (const uid of [UID_CROSS_SCHOOL, UID_PENDING, UID_GUARDIAN, UID_OUTSIDER, null]) {
    await assertFails(dbFor(uid).doc(pathStr).get());
  }

  // Owner and Settings-Edit in SCHOOL_1 can update
  await assertSucceeds(dbFor(UID_OWNER).doc(pathStr).set(validPrivacyProfile(SCHOOL_1, UID_OWNER, "Owner")));
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(pathStr).set(validPrivacyProfile(SCHOOL_1, UID_SETTINGS_ADMIN, "Admin")));

  // Student staff, teacher, fee clerk, view-only, cross-school, guardian cannot write
  for (const uid of [UID_STUDENT_STAFF, UID_TEACHER, UID_FEE_CLERK, UID_VIEW_ONLY, UID_CROSS_SCHOOL, UID_GUARDIAN, UID_OUTSIDER]) {
    await assertFails(dbFor(uid).doc(pathStr).set(validPrivacyProfile(SCHOOL_1, uid)));
  }

  // Schema validation: responseTimePromiseDays > 365 rejected, mismatched schoolId rejected
  const badDays = validPrivacyProfile(SCHOOL_1, UID_OWNER);
  badDays.responseTimePromiseDays = 400;
  await assertFails(dbFor(UID_OWNER).doc(pathStr).set(badDays));
  await assertFails(dbFor(UID_OWNER).doc(pathStr).set(validPrivacyProfile(SCHOOL_2, UID_OWNER)));

  // Delete: Owner only
  await assertFails(dbFor(UID_SETTINGS_ADMIN).doc(pathStr).delete());
  await assertSucceeds(dbFor(UID_OWNER).doc(pathStr).delete());
});

test("M6-02: retentionSettings RBAC — strictly Owner / Settings-Edit in school; guardians & regular staff denied", async () => {
  const pathStr = `organisations/${ORG_ID}/retentionSettings/${SCHOOL_1}`;

  await assertSucceeds(dbFor(UID_OWNER).doc(pathStr).get());
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(pathStr).get());
  for (const uid of [UID_STUDENT_STAFF, UID_TEACHER, UID_FEE_CLERK, UID_VIEW_ONLY, UID_CROSS_SCHOOL, UID_PENDING, UID_GUARDIAN, UID_OUTSIDER, null]) {
    await assertFails(dbFor(uid).doc(pathStr).get());
  }

  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(pathStr).set(validRetentionSettings(SCHOOL_1, UID_SETTINGS_ADMIN)));
  await assertFails(dbFor(UID_STUDENT_STAFF).doc(pathStr).set(validRetentionSettings(SCHOOL_1, UID_STUDENT_STAFF)));
  await assertFails(dbFor(UID_CROSS_SCHOOL).doc(pathStr).set(validRetentionSettings(SCHOOL_1, UID_CROSS_SCHOOL)));
  await assertFails(dbFor(UID_GUARDIAN).doc(pathStr).set(validRetentionSettings(SCHOOL_1, UID_GUARDIAN)));

  await assertFails(dbFor(UID_SETTINGS_ADMIN).doc(pathStr).delete());
  await assertSucceeds(dbFor(UID_OWNER).doc(pathStr).delete());
});

test("M6-03: consentRecords RBAC — student staff & Settings-Edit can read/write; guardians/teachers/fee clerks/cross-school denied", async () => {
  const docPath = `organisations/${ORG_ID}/consentRecords/stu_1`;
  const newPath = `organisations/${ORG_ID}/consentRecords/stu_2`;

  // Read
  for (const uid of [UID_OWNER, UID_SETTINGS_ADMIN, UID_STUDENT_STAFF, UID_VIEW_ONLY]) {
    await assertSucceeds(dbFor(uid).doc(docPath).get());
  }
  for (const uid of [UID_TEACHER, UID_FEE_CLERK, UID_CROSS_SCHOOL, UID_PENDING, UID_GUARDIAN, UID_OUTSIDER, null]) {
    await assertFails(dbFor(uid).doc(docPath).get());
  }

  // List scoped by schoolId
  await assertSucceeds(dbFor(UID_STUDENT_STAFF).collection(`organisations/${ORG_ID}/consentRecords`).where("schoolId", "==", SCHOOL_1).get());
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).collection(`organisations/${ORG_ID}/consentRecords`).where("schoolId", "==", SCHOOL_1).get());
  await assertFails(dbFor(UID_GUARDIAN).collection(`organisations/${ORG_ID}/consentRecords`).where("schoolId", "==", SCHOOL_1).get());
  await assertFails(dbFor(UID_CROSS_SCHOOL).collection(`organisations/${ORG_ID}/consentRecords`).where("schoolId", "==", SCHOOL_1).get());

  // Create & update
  await assertSucceeds(dbFor(UID_STUDENT_STAFF).doc(newPath).set(validConsentRecord(SCHOOL_1, "stu_2", UID_STUDENT_STAFF)));
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(docPath).update({
    entries: { p_photo: { status: "WITHDRAWN", noteShort: "Parent withdrew" } },
    updatedByUid: UID_SETTINGS_ADMIN,
    updatedByName: "Admin",
    updatedAtMs: 1765350001000,
    updatedAt: pastTs(),
  }));
  await assertFails(dbFor(UID_VIEW_ONLY).doc(docPath).update({
    entries: {}, updatedByUid: UID_VIEW_ONLY, updatedByName: "V", updatedAtMs: 1765350002000, updatedAt: pastTs(),
  }));
  await assertFails(dbFor(UID_TEACHER).doc(docPath).update({
    entries: {}, updatedByUid: UID_TEACHER, updatedByName: "T", updatedAtMs: 1765350002000, updatedAt: pastTs(),
  }));
  await assertFails(dbFor(UID_GUARDIAN).doc(docPath).update({
    entries: {}, updatedByUid: UID_GUARDIAN, updatedByName: "G", updatedAtMs: 1765350002000, updatedAt: pastTs(),
  }));

  // Cannot mismatch studentId != docId
  await assertFails(dbFor(UID_STUDENT_STAFF).doc(newPath).set(validConsentRecord(SCHOOL_1, "stu_other", UID_STUDENT_STAFF)));

  // Delete: Owner only
  await assertFails(dbFor(UID_STUDENT_STAFF).doc(docPath).delete());
  await assertSucceeds(dbFor(UID_OWNER).doc(docPath).delete());
});

test("M6-04: dataRequests & incidentLog RBAC — Owner / Settings-Edit only; all other roles & guardians denied", async () => {
  const reqPath = `organisations/${ORG_ID}/dataRequests/req_1`;
  const incPath = `organisations/${ORG_ID}/incidentLog/inc_1`;

  // Allowed: Owner & Settings-Edit (same school)
  await assertSucceeds(dbFor(UID_OWNER).doc(reqPath).get());
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(reqPath).get());
  await assertSucceeds(dbFor(UID_OWNER).doc(incPath).get());
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(incPath).get());

  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).collection(`organisations/${ORG_ID}/dataRequests`).where("schoolId", "==", SCHOOL_1).get());
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).collection(`organisations/${ORG_ID}/incidentLog`).where("schoolId", "==", SCHOOL_1).get());

  // Denied: everyone else (including student staff, view-only, cross-school, guardian, outsider)
  for (const uid of [UID_STUDENT_STAFF, UID_TEACHER, UID_FEE_CLERK, UID_VIEW_ONLY, UID_CROSS_SCHOOL, UID_PENDING, UID_GUARDIAN, UID_OUTSIDER, null]) {
    await assertFails(dbFor(uid).doc(reqPath).get());
    await assertFails(dbFor(uid).doc(incPath).get());
    await assertFails(dbFor(uid).collection(`organisations/${ORG_ID}/dataRequests`).where("schoolId", "==", SCHOOL_1).get());
    await assertFails(dbFor(uid).collection(`organisations/${ORG_ID}/incidentLog`).where("schoolId", "==", SCHOOL_1).get());
  }

  // Create & update
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(`organisations/${ORG_ID}/dataRequests/req_2`).set(validDataRequest(SCHOOL_1, UID_SETTINGS_ADMIN)));
  await assertSucceeds(dbFor(UID_SETTINGS_ADMIN).doc(`organisations/${ORG_ID}/incidentLog/inc_2`).set(validIncidentLog(SCHOOL_1, UID_SETTINGS_ADMIN)));
  await assertFails(dbFor(UID_STUDENT_STAFF).doc(`organisations/${ORG_ID}/dataRequests/req_3`).set(validDataRequest(SCHOOL_1, UID_STUDENT_STAFF)));
  await assertFails(dbFor(UID_STUDENT_STAFF).doc(`organisations/${ORG_ID}/incidentLog/inc_3`).set(validIncidentLog(SCHOOL_1, UID_STUDENT_STAFF)));
  await assertFails(dbFor(UID_GUARDIAN).doc(`organisations/${ORG_ID}/dataRequests/req_4`).set(validDataRequest(SCHOOL_1, UID_GUARDIAN)));

  // Reject invalid enum values
  const badReq = validDataRequest(SCHOOL_1, UID_OWNER);
  badReq.type = "UNKNOWN_TYPE";
  await assertFails(dbFor(UID_OWNER).doc(`organisations/${ORG_ID}/dataRequests/req_bad`).set(badReq));
  const badInc = validIncidentLog(SCHOOL_1, UID_OWNER);
  badInc.status = "INVALID";
  await assertFails(dbFor(UID_OWNER).doc(`organisations/${ORG_ID}/incidentLog/inc_bad`).set(badInc));

  // Delete: Owner only
  await assertFails(dbFor(UID_SETTINGS_ADMIN).doc(reqPath).delete());
  await assertFails(dbFor(UID_SETTINGS_ADMIN).doc(incPath).delete());
  await assertSucceeds(dbFor(UID_OWNER).doc(reqPath).delete());
  await assertSucceeds(dbFor(UID_OWNER).doc(incPath).delete());
});

test("M6-05: Erasure rules — Owner-only feeReceipt anonymisation (studentName+fatherName only) and Owner-only childSummaries delete", async () => {
  const rcptPath = `organisations/${ORG_ID}/feeReceipts/rcpt_1`;
  const summaryPath = `organisations/${ORG_ID}/childSummaries/stu_1`;

  // Non-owners CANNOT anonymise fee receipts
  for (const uid of [UID_SETTINGS_ADMIN, UID_FEE_CLERK, UID_STUDENT_STAFF, UID_GUARDIAN]) {
    await assertFails(dbFor(uid).doc(rcptPath).update({
      studentName: "Former student #tu_1",
      fatherName: "",
    }));
  }

  // Owner CANNOT change amounts or set non-empty fatherName via anonymisation branch
  await assertFails(dbFor(UID_OWNER).doc(rcptPath).update({
    studentName: "Former student #tu_1",
    fatherName: "Still Named",
  }));
  await assertFails(dbFor(UID_OWNER).doc(rcptPath).update({
    studentName: "Former student #tu_1",
    fatherName: "",
    amountPaid: 0,
  }));

  // Owner CAN anonymise studentName + clear fatherName while keeping all financial amounts intact
  await assertSucceeds(dbFor(UID_OWNER).doc(rcptPath).update({
    studentName: "Former student #tu_1",
    fatherName: "",
  }));

  // childSummaries delete: Owner only (Settings Admin, Student Staff, Guardian denied)
  for (const uid of [UID_SETTINGS_ADMIN, UID_STUDENT_STAFF, UID_GUARDIAN, UID_OUTSIDER]) {
    await assertFails(dbFor(uid).doc(summaryPath).delete());
  }
  await assertSucceeds(dbFor(UID_OWNER).doc(summaryPath).delete());
});

test("M6-06: auditLog accepts all 6 new M6 targetTypes (counts-only studentErasure, privacyProfile, retentionSettings, consentRecord, dataRequest, incidentLog)", async () => {
  const ts = pastTs();
  const types = [
    "privacyProfile",
    "retentionSettings",
    "consentRecord",
    "dataRequest",
    "studentErasure",
    "incidentLog",
  ];
  for (let i = 0; i < types.length; i++) {
    const t = types[i];
    await assertSucceeds(
      dbFor(UID_OWNER).doc(`organisations/${ORG_ID}/auditLog/aud_m6_${i}`).set({
        actorUid: UID_OWNER,
        actorName: "Owner",
        action: `M6_${t.toUpperCase()}`,
        targetType: t,
        targetId: `target_${i}`,
        summary: "Counts-only summary: 4 deleted, 2 receipts anonymised",
        createdAt: ts,
      })
    );
  }
});
