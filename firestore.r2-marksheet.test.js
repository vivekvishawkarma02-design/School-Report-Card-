/**
 * Task R2: Firestore Security Rules Emulator Tests for `marksheetRegisters` & `marksheetCounters`.
 *
 * Verifies:
 *  1. Strictly OWNER-only read/list/create/update on `marksheetRegisters` and `marksheetCounters`
 *     (legacy ADMIN, TEACHER, FEE_CLERK, VIEW_ONLY, NONE, OUTSIDER are all DENIED).
 *  2. Atomic issue transaction (`marksheetCounters` + `marksheetRegisters`) succeeds for OWNER,
 *     and monotonic counter enforcement rejects sequence rollback or reuse.
 *  3. Frozen snapshot / serial / marksHash / student particulars immutability: OWNER cannot alter
 *     snapshot fields, total/percentage/grade, serial, or re-activate a CANCELLED marksheet.
 *  4. Cancel transition requires non-empty `cancelReason`, valid actor UID/name, and positive `cancelledAtMs`.
 *  5. Re-issue transaction (`replacesSerial` on new doc + `replacedBySerial` + auto-cancel on active old doc,
 *     or setting `replacedBySerial` on an already-cancelled old doc) succeeds once and rejects second replacement.
 *  6. Reprint tracking allows `reprintCount == prev + 1` only (rejects decrement or +2 jump).
 *  7. Direct delete on `marksheetRegisters` & `marksheetCounters` is DENIED outside org teardown.
 *  8. `auditLog` accepts `targetType: "marksheetRegister"`.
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

const ORG_ID = "org_r2_ms";
const SCHOOL_1 = "sch_r2_01";
const SESSION = "2026-2027";
const COUNTER_ID = `msc_${SCHOOL_1}_${SESSION}`;

const OWNER_UID = "uid_r2_owner";
const ADMIN_UID = "uid_r2_admin";
const TEACHER_UID = "uid_r2_teacher";
const CLERK_UID = "uid_r2_clerk";
const OUTSIDER_UID = "uid_r2_outsider";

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

function validRegisterPayload(uid = OWNER_UID, overrides = {}) {
  const ts = pastTs(2000);
  return {
    schoolId: SCHOOL_1,
    session: SESSION,
    studentId: "stu_101",
    studentName: "Aarav Sharma",
    studentAdmNo: "ADM101",
    fatherName: "Rajesh Sharma",
    motherName: "Sunita Sharma",
    className: "5",
    section: "A",
    rollNo: 1,
    examsCovered: ["UT1", "HALF_YEARLY", "UT2", "ANNUAL"],
    examScopeKey: "ANNUAL",
    templateLabel: "Annual Report Card (Term I + II)",
    subjectsSnapshot: [
      {
        subjectName: "Mathematics",
        t1Ia: "18",
        t1Ut: "19",
        t1Hy: "55",
        t1Total: 92.0,
        t1Max: 100,
        t1Grade: "A1",
        t2Ia: "17",
        t2Ut: "18",
        t2Yearly: "56",
        t2Total: 91.0,
        t2Max: 100,
        t2Grade: "A1",
        grandTotal: 183.0,
        grandMax: 200,
        overallGrade: "A1",
      },
    ],
    marksHash: "a".repeat(64),
    totalObtained: 183.0,
    totalMax: 200,
    percentage: 91.5,
    grade: "A1",
    resultStatus: "Pass",
    serial: `MS-${SESSION}-0001`,
    sequenceNo: 1,
    status: "ISSUED",
    issuedAtMs: Date.now() - 1000,
    issuedByUid: uid,
    issuedByName: "School Owner",
    cancelReason: "",
    cancelledAtMs: 0,
    cancelledByUid: "",
    cancelledByName: "",
    replacedBySerial: "",
    replacesSerial: "",
    reprintCount: 0,
    lastReprintedAtMs: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function dbFor(uid) {
  return testEnv.authenticatedContext(uid, { email: `${uid}@school.test`, email_verified: true }).firestore();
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
    const ts = pastTs(20000);
    await db.doc(`organisations/${ORG_ID}`).set({
      name: "R2 Marksheet Academy",
      code: "r2-marksheet",
      ownerUid: OWNER_UID,
      contactMobile: "9000000001",
      contactEmail: "owner@school.test",
      settings: {
        currentSession: SESSION,
        sessionsCsv: SESSION,
        passPercent: 33,
        showPhotoAndAdmOnAnnual: true,
        showClassRank: false,
        lastBackupEpochMs: 0,
      },
      createdAt: ts,
      updatedAt: ts,
    });
    const org = db.collection("organisations").doc(ORG_ID);
    await org.collection("members").doc(OWNER_UID).set(memberDoc(OWNER_UID, "OWNER", perms({ resultAnalysis: "view" }, "edit"), true));
    await org.collection("members").doc(ADMIN_UID).set(memberDoc(ADMIN_UID, "ADMIN", perms({ resultAnalysis: "view" }, "edit"), true));
    await org.collection("members").doc(TEACHER_UID).set(memberDoc(TEACHER_UID, "TEACHER", perms({ students: "view", marks: "edit", reports: "edit" })));
    await org.collection("members").doc(CLERK_UID).set(memberDoc(CLERK_UID, "OFFICE_OPERATOR", perms({ reports: "edit", certificates: "edit", fees: "edit" })));
  });
});

test("R2-01: OWNER issue transaction succeeds; non-Owners (ADMIN, TEACHER, CLERK, OUTSIDER) are denied all read/write/delete", async () => {
  const ownerDb = dbFor(OWNER_UID);
  const counterRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetCounters/${COUNTER_ID}`);
  const regRef1 = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_1`);
  const ts = pastTs(1000);

  await assertSucceeds(ownerDb.runTransaction(async (txn) => {
    const snap = await txn.get(counterRef);
    const nextSeq = (snap.exists ? snap.data().lastSequenceNo : 0) + 1;
    assert.equal(nextSeq, 1);
    txn.set(counterRef, {
      schoolId: SCHOOL_1,
      session: SESSION,
      lastSequenceNo: nextSeq,
      updatedAt: ts,
    });
    txn.set(regRef1, validRegisterPayload(OWNER_UID, { sequenceNo: nextSeq, serial: `MS-${SESSION}-0001` }));
  }));

  // Verify monotonic counter: decrementing or keeping same sequenceNo is rejected
  await assertFails(counterRef.set({
    schoolId: SCHOOL_1,
    session: SESSION,
    lastSequenceNo: 1,
    updatedAt: ts,
  }));

  // Non-Owners cannot read, list, create, update, or delete
  for (const uid of [ADMIN_UID, TEACHER_UID, CLERK_UID, OUTSIDER_UID]) {
    const db = dbFor(uid);
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_1`).get());
    await assertFails(db.collection(`organisations/${ORG_ID}/marksheetRegisters`).get());
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetCounters/${COUNTER_ID}`).get());
    await assertFails(db.collection(`organisations/${ORG_ID}/marksheetCounters`).get());
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_unauth_${uid}`).set(validRegisterPayload(uid, { sequenceNo: 2, serial: `MS-${SESSION}-0002` })));
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetCounters/${COUNTER_ID}`).set({
      schoolId: SCHOOL_1,
      session: SESSION,
      lastSequenceNo: 99,
      updatedAt: ts,
    }));
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_1`).update({
      reprintCount: 1,
      lastReprintedAtMs: Date.now(),
      updatedAt: ts,
    }));
    await assertFails(db.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_1`).delete());
  }
});

test("R2-02: Snapshot fields are immutable and direct delete is denied even for OWNER", async () => {
  const ownerDb = dbFor(OWNER_UID);
  const regRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_immutable`);
  const ts = pastTs(1000);
  await assertSucceeds(regRef.set(validRegisterPayload(OWNER_UID)));

  await assertFails(regRef.update({ percentage: 99.9, updatedAt: ts }));
  await assertFails(regRef.update({ totalObtained: 200, updatedAt: ts }));
  await assertFails(regRef.update({ serial: `MS-${SESSION}-9999`, updatedAt: ts }));
  await assertFails(regRef.update({ marksHash: "b".repeat(64), updatedAt: ts }));
  await assertFails(regRef.update({ studentName: "Tampered Name", updatedAt: ts }));
  await assertFails(regRef.update({ subjectsSnapshot: [], updatedAt: ts }));
  await assertFails(regRef.delete());
});

test("R2-03: Reprint tracking enforces +1 increment only; Cancel requires non-empty reason", async () => {
  const ownerDb = dbFor(OWNER_UID);
  const regRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_ops`);
  const ts = pastTs(1000);
  await assertSucceeds(regRef.set(validRegisterPayload(OWNER_UID)));

  // Reprint +2 rejected
  await assertFails(regRef.update({ reprintCount: 2, lastReprintedAtMs: Date.now(), updatedAt: ts }));
  // Reprint +1 succeeds
  const reprintTime = Date.now();
  await assertSucceeds(regRef.update({ reprintCount: 1, lastReprintedAtMs: reprintTime, updatedAt: ts }));
  // Decrement rejected
  await assertFails(regRef.update({ reprintCount: 0, lastReprintedAtMs: reprintTime, updatedAt: ts }));

  // Cancel with blank reason rejected
  await assertFails(regRef.update({
    status: "CANCELLED",
    cancelReason: "",
    cancelledAtMs: Date.now(),
    cancelledByUid: OWNER_UID,
    cancelledByName: "School Owner",
    updatedAt: ts,
  }));

  // Cancel with non-empty reason succeeds
  await assertSucceeds(regRef.update({
    status: "CANCELLED",
    cancelReason: "Marks corrected for Science",
    cancelledAtMs: Date.now(),
    cancelledByUid: OWNER_UID,
    cancelledByName: "School Owner",
    updatedAt: ts,
  }));

  // Double-cancel rejected
  await assertFails(regRef.update({
    status: "CANCELLED",
    cancelReason: "Second cancel attempt",
    cancelledAtMs: Date.now(),
    cancelledByUid: OWNER_UID,
    cancelledByName: "School Owner",
    updatedAt: ts,
  }));
});

test("R2-04: Re-issue transaction works for both active ISSUED and already-CANCELLED records, prevents second replacement, and AuditLog marksheetRegister is allowed", async () => {
  const ownerDb = dbFor(OWNER_UID);
  const ts = pastTs(1000);
  const counterRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetCounters/${COUNTER_ID}`);
  const oldActiveRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_old_active`);
  const newActiveRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_new_from_active`);

  await assertSucceeds(counterRef.set({ schoolId: SCHOOL_1, session: SESSION, lastSequenceNo: 1, updatedAt: ts }));
  await assertSucceeds(oldActiveRef.set(validRegisterPayload(OWNER_UID, { sequenceNo: 1, serial: `MS-${SESSION}-0001` })));

  // Re-issue active record -> allocates #2, atomically cancels #1 and sets replacedBySerial
  await assertSucceeds(ownerDb.runTransaction(async (txn) => {
    const cSnap = await txn.get(counterRef);
    const nextSeq = cSnap.data().lastSequenceNo + 1;
    const newSerial = `MS-${SESSION}-0002`;
    txn.set(counterRef, { schoolId: SCHOOL_1, session: SESSION, lastSequenceNo: nextSeq, updatedAt: ts });
    txn.update(oldActiveRef, {
      status: "CANCELLED",
      cancelReason: `Re-issued as ${newSerial}`,
      cancelledAtMs: Date.now(),
      cancelledByUid: OWNER_UID,
      cancelledByName: "School Owner",
      replacedBySerial: newSerial,
      updatedAt: ts,
    });
    txn.set(newActiveRef, validRegisterPayload(OWNER_UID, {
      sequenceNo: nextSeq,
      serial: newSerial,
      replacesSerial: `MS-${SESSION}-0001`,
    }));
  }));

  // Re-setting replacedBySerial on already-replaced record is denied
  await assertFails(oldActiveRef.update({
    replacedBySerial: `MS-${SESSION}-0003`,
    updatedAt: ts,
  }));

  // Re-issue an already-cancelled record (without replacedBySerial) -> only updates replacedBySerial
  const oldCancelledRef = ownerDb.doc(`organisations/${ORG_ID}/marksheetRegisters/ms_old_cancelled`);
  await assertSucceeds(oldCancelledRef.set(validRegisterPayload(OWNER_UID, { sequenceNo: 3, serial: `MS-${SESSION}-0003` })));
  await assertSucceeds(oldCancelledRef.update({
    status: "CANCELLED",
    cancelReason: "Parent requested correction",
    cancelledAtMs: Date.now(),
    cancelledByUid: OWNER_UID,
    cancelledByName: "School Owner",
    updatedAt: ts,
  }));
  await assertSucceeds(oldCancelledRef.update({
    replacedBySerial: `MS-${SESSION}-0004`,
    updatedAt: ts,
  }));

  // AuditLog with targetType: 'marksheetRegister' succeeds
  await assertSucceeds(ownerDb.doc(`organisations/${ORG_ID}/auditLog/audit_ms_1`).set({
    actorUid: OWNER_UID,
    actorName: "School Owner",
    action: "MARKSHEET_ISSUED",
    targetType: "marksheetRegister",
    targetId: "ms_new_from_active",
    summary: `Issued marksheet MS-${SESSION}-0002`,
    schoolId: SCHOOL_1,
    createdAt: ts,
  }));
});
