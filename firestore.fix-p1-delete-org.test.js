/**
 * FIX-P1 PART 2 — Full Delete Organisation Emulator Test.
 *
 * Seeds documents in EVERY SINGLE ONE of the 65 organisation-level subcollections
 * and 5 school-level subcollections defined in firestore.rules, plus orgCodes,
 * organisations/{orgId}, and users/{ownerUid}, then:
 * 1. Runs the exact OrgCloudRepository.deleteOrganisation sequence as OWNER and
 *    verifies that ZERO documents remain anywhere under the organisation and
 *    orgCodes/{code} is freed.
 * 2. Verifies that non-Owners (ADMIN, TEACHER, FEE_CLERK, VIEW_ONLY, NONE,
 *    PENDING, OUTSIDER) CANNOT delete organisations/{orgId}, orgCodes/{code},
 *    or teardown-only collections.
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

const ORG_ID = "org_del_p1";
const ORG_CODE = "del-p1-school";
const SCHOOL_1 = "sch_del_01";
const SESSION = "2026-27";
const TODAY_ISO = "2026-04-15";

const OWNER_UID = "uid_del_owner";
const ADMIN_UID = "uid_del_admin";
const TEACHER_UID = "uid_del_teacher";
const FEE_CLERK_UID = "uid_del_feeclerk";
const VIEW_ONLY_UID = "uid_del_viewonly";
const NONE_UID = "uid_del_none";
const PENDING_UID = "uid_del_pending";
const OUTSIDER_UID = "uid_del_outsider";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

// All 65 org-level subcollections (besides schools and members) defined in firestore.rules
const ALL_ORG_SUBCOLLECTIONS = [
  "joinRequests",
  "inviteCodes",
  "savedRoles",
  "auditLog",
  "deletedUsers",
  "teachers",
  "periodStructures",
  "classAssignments",
  "subjectRules",
  "timetableCells",
  "timetableLayouts",
  "teacherLeaves",
  "substitutions",
  "timetableUndoSnapshots",
  "teacherScopes",
  "teacherAttendance",
  "schoolCalendars",
  "studentAttendance",
  "studentAttendanceEditLogs",
  "feeStructures",
  "studentFeeOverrides",
  "feeReceipts",
  "feeMessageSentLogs",
  "schoolNotices",
  "feeAuditLogs",
  "schoolCertificates",
  "cashBookSettings",
  "cashBookEntries",
  "cashBookDayClosings",
  "cashBookAuditLogs",
  "enquirySettings",
  "admissionEnquiries",
  "examSchedules",
  "examRooms",
  "examSeatings",
  "examInvigilatorDuties",
  "stockTransactions",
  "transportRoutes",
  "transportVehicleDocuments",
  "transportSettings",
  "salaryRuleConfigs",
  "staffSalaryProfiles",
  "salaryMonthlyRecords",
  "staffSalaryAdvances",
  "salaryMonthLocks",
  "salaryAuditLogs",
  "schoolClassOrders",
  "sessionTransitions",
  "promotionRecords",
  "bulkImportLogs",
  "backupExportLogs",
  "classDiaryEntries",
  "classDiaryHistory",
  "schoolBirthdayConfigs",
  "birthdayWishes",
  "studentRemarks",
  "studentRemarkCategories",
  "parentMeetings",
  "studentAuthorizedPickups",
  "gatePasses",
  "visitorEntries",
  "schoolSignatures",
  "schoolSignaturePrintConfigs",
  "marksheetRegisters",
  "marksheetCounters",
  "privacyProfile",
  "retentionSettings",
  "consentRecords",
  "dataRequests",
  "incidentLog",
];

const SCHOOL_SUBCOLLECTIONS = [
  "students",
  "marks",
  "markEditLogs",
  "coScholastic",
  "termInfo",
];

function perms(overrides = {}, defaultLevel = "none") {
  const out = {};
  for (const k of ALL_MODULES) out[k] = defaultLevel;
  return { ...out, ...overrides };
}

function pastTs(msAgo = 10000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

let testEnv;

function dbFor(uid) {
  return testEnv.authenticatedContext(uid, { email: `${uid}@test.local`, email_verified: true }).firestore();
}

async function seedFullOrgWithEveryCollection() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const org = db.collection("organisations").doc(ORG_ID);
    const ts = pastTs(30000);

    await db.collection("orgCodes").doc(ORG_CODE).set({
      orgId: ORG_ID, name: "Delete Test Academy", ownerUid: OWNER_UID, createdAt: ts,
    });
    await org.set({
      name: "Delete Test Academy", code: ORG_CODE, ownerUid: OWNER_UID,
      contactMobile: "9876543210", contactEmail: "owner@test.local",
      settings: {
        currentSession: SESSION, sessionsCsv: SESSION, passPercent: 33,
        showPhotoAndAdmOnAnnual: true, showClassRank: false, lastBackupEpochMs: Date.now(),
      },
      createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(OWNER_UID).set({
      uid: OWNER_UID, name: "Owner", email: "owner@test.local",
      memberships: [
        { orgId: ORG_ID, orgName: "Delete Test Academy", orgCode: ORG_CODE, role: "OWNER", status: "active" },
        { orgId: "org_other", orgName: "Other School", orgCode: "other-school", role: "OWNER", status: "active" },
      ],
      pendingRequests: [], createdAt: ts, updatedAt: ts,
    });

    const mkMember = (uid, role, p) => ({
      uid, name: uid, email: `${uid}@test.local`, mobile: "9876543210",
      role, status: "active", allSchools: role === "OWNER" || role === "ADMIN",
      schools: role === "OWNER" || role === "ADMIN" ? [] : [SCHOOL_1],
      permissions: p, teacherProfileCompleted: true, teacherPhotoBase64: "",
      requestedSubjects: [], requestedClasses: [], assignedClassSubjects: [],
      customRoleName: "", savedRoleId: "", lastActiveAt: ts, createdAt: ts, updatedAt: ts,
    });
    await org.collection("members").doc(OWNER_UID).set(mkMember(OWNER_UID, "OWNER", perms({ resultAnalysis: "view" }, "edit")));
    await org.collection("members").doc(ADMIN_UID).set(mkMember(ADMIN_UID, "ADMIN", perms({ resultAnalysis: "view" }, "edit")));
    await org.collection("members").doc(TEACHER_UID).set(mkMember(TEACHER_UID, "TEACHER", perms({ students: "view", marks: "edit" })));
    await org.collection("members").doc(FEE_CLERK_UID).set(mkMember(FEE_CLERK_UID, "OTHER", perms({ fees: "edit" })));
    await org.collection("members").doc(VIEW_ONLY_UID).set(mkMember(VIEW_ONLY_UID, "OTHER", perms({}, "view")));
    await org.collection("members").doc(NONE_UID).set(mkMember(NONE_UID, "OTHER", perms()));

    // School + all 5 school-level subcollections
    const sch = org.collection("schools").doc(SCHOOL_1);
    await sch.set({
      schoolKey: SCHOOL_1, name: "Main School", address: "Road 1", mobile: "9876543210",
      email: "s@test.local", logoBase64: "", active: true, classGroups: [], classes: [],
      createdAt: ts, updatedAt: ts,
    });
    await sch.collection("students").doc("stu_1").set({
      schoolId: SCHOOL_1, classId: "c1", session: SESSION, admNo: "A1", name: "Test Student",
      fatherName: "F", motherName: "M", dob: "2015-01-01", mobile: "9999999999", address: "A",
      photoBase64: "", className: "Class 1", section: "A", rollNo: 1, sample: false,
      createdAt: ts, updatedAt: ts,
    });
    await sch.collection("marks").doc("m_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, className: "Class 1", subjectName: "Math",
      componentKey: "T1_UT", rawValue: "18", updatedByUid: OWNER_UID, updatedByName: "Owner",
      clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await sch.collection("markEditLogs").doc("ml_1").set({
      markDocId: "m_1", studentId: "stu_1", studentName: "Test Student", schoolId: SCHOOL_1,
      className: "Class 1", subjectName: "Math", componentKey: "T1_UT", oldValue: "", newValue: "18",
      editorUid: OWNER_UID, editorName: "Owner", clientEditedAtMs: 1000, createdAt: ts,
    });
    await sch.collection("coScholastic").doc("co_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, areaCode: "ART", grade: "A",
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await sch.collection("termInfo").doc("ti_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, daysPresent: 90, workingDays: 100,
      remarks: "Good", promotedTo: "", reportDate: TODAY_ISO, updatedByUid: OWNER_UID,
      createdAt: ts, updatedAt: ts,
    });

    // Seed one document in EVERY SINGLE ONE of the 65 org-level subcollections
    // Using realistic schoolId / className / section / status / etc. so any rule referencing existing().schoolId works
    for (const col of ALL_ORG_SUBCOLLECTIONS) {
      const docId = col === "periodStructures" || col === "timetableLayouts" || col === "schoolClassOrders" ||
        col === "schoolBirthdayConfigs" || col === "studentRemarkCategories" || col === "schoolSignaturePrintConfigs" ||
        col === "privacyProfile" || col === "retentionSettings"
        ? SCHOOL_1
        : col === "joinRequests"
          ? PENDING_UID
          : col === "teacherScopes"
            ? TEACHER_UID
            : col === "consentRecords"
              ? "stu_1"
              : `doc_${col}_1`;
      await org.collection(col).doc(docId).set({
        schoolId: SCHOOL_1,
        session: SESSION,
        className: "Class 1",
        section: "A",
        studentId: "stu_1",
        uid: PENDING_UID,
        teacherUid: TEACHER_UID,
        authorUid: OWNER_UID,
        createdByUid: OWNER_UID,
        actorUid: OWNER_UID,
        sourceModule: "MANUAL",
        status: "ACTIVE",
        createdAt: ts,
        updatedAt: ts,
      });
    }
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
  await seedFullOrgWithEveryCollection();
});

async function deleteCollectionInChunks(db, colRef, label) {
  while (true) {
    let snap;
    try {
      snap = await colRef.limit(200).get();
    } catch (e) {
      throw new Error(`LIST failed on ${label}: ${e.message}`);
    }
    if (snap.empty) break;
    const batch = db.batch();
    snap.docs.forEach((d) => batch.delete(d.ref));
    try {
      await batch.commit();
    } catch (e) {
      throw new Error(`DELETE failed on ${label}: ${e.message}`);
    }
  }
}

test("DELETE-ORG-01: OWNER full deleteOrganisation removes EVERY collection (all 65 org + 5 school subcollections + orgCodes + root + user membership) leaving NOTHING behind", async () => {
  const db = dbFor(OWNER_UID);
  const orgRef = db.collection("organisations").doc(ORG_ID);
  const codeRef = db.collection("orgCodes").doc(ORG_CODE);

  // Step 1: Delete orgCode and org root first (activates isOrgTeardown(orgId))
  const startBatch = db.batch();
  startBatch.delete(codeRef);
  startBatch.delete(orgRef);
  await assertSucceeds(startBatch.commit());

  // Step 2: Delete all school subcollections + school docs
  const schoolsSnap = await assertSucceeds(orgRef.collection("schools").get());
  for (const schoolDoc of schoolsSnap.docs) {
    for (const sub of SCHOOL_SUBCOLLECTIONS) {
      await deleteCollectionInChunks(db, schoolDoc.ref.collection(sub), `schools/${schoolDoc.id}/${sub}`);
    }
    await assertSucceeds(schoolDoc.ref.delete());
  }

  // Step 3: Delete ALL 65 org-level subcollections (including schoolSignatures, schoolSignaturePrintConfigs, marksheetRegisters, marksheetCounters)
  for (const sub of ALL_ORG_SUBCOLLECTIONS) {
    await deleteCollectionInChunks(db, orgRef.collection(sub), sub);
  }

  // Step 4: Delete non-owner members first
  const membersSnap = await assertSucceeds(orgRef.collection("members").get());
  for (const mDoc of membersSnap.docs) {
    if (mDoc.id !== OWNER_UID) {
      await assertSucceeds(mDoc.ref.delete());
    }
  }

  // Step 5: Delete owner's member doc + remove org from users/{ownerUid}
  const userRef = db.collection("users").doc(OWNER_UID);
  const userSnap = await assertSucceeds(userRef.get());
  const remaining = (userSnap.data().memberships || []).filter((m) => m.orgId !== ORG_ID);
  const finalBatch = db.batch();
  finalBatch.delete(orgRef.collection("members").doc(OWNER_UID));
  finalBatch.update(userRef, {
    memberships: remaining,
    updatedAt: FieldValue.serverTimestamp(),
  });
  await assertSucceeds(finalBatch.commit());

  // Verify with rules disabled that ABSOLUTELY NOTHING remains under organisations/{ORG_ID} or orgCodes/{ORG_CODE}
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    assert.equal((await adminDb.collection("organisations").doc(ORG_ID).get()).exists, false, "org root must be deleted");
    assert.equal((await adminDb.collection("orgCodes").doc(ORG_CODE).get()).exists, false, "orgCode must be deleted");
    assert.equal((await adminDb.collection("organisations").doc(ORG_ID).collection("members").get()).empty, true, "members must be empty");
    assert.equal((await adminDb.collection("organisations").doc(ORG_ID).collection("schools").get()).empty, true, "schools must be empty");
    for (const sub of SCHOOL_SUBCOLLECTIONS) {
      const s = await adminDb.collection("organisations").doc(ORG_ID).collection("schools").doc(SCHOOL_1).collection(sub).get();
      assert.equal(s.empty, true, `school subcollection ${sub} must be empty`);
    }
    for (const sub of ALL_ORG_SUBCOLLECTIONS) {
      const s = await adminDb.collection("organisations").doc(ORG_ID).collection(sub).get();
      assert.equal(s.empty, true, `org subcollection ${sub} must be empty`);
    }
    const u = (await adminDb.collection("users").doc(OWNER_UID).get()).data();
    assert.equal(u.memberships.length, 1, "owner's other org membership must remain untouched");
    assert.equal(u.memberships[0].orgId, "org_other");
  });
});

test("DELETE-ORG-02: Non-Owners (ADMIN, TEACHER, FEE_CLERK, VIEW_ONLY, NONE, PENDING, OUTSIDER) CANNOT delete organisation, orgCode, or teardown collections", async () => {
  const nonOwners = [ADMIN_UID, TEACHER_UID, FEE_CLERK_UID, VIEW_ONLY_UID, NONE_UID, PENDING_UID, OUTSIDER_UID];
  for (const uid of nonOwners) {
    const db = dbFor(uid);
    const orgRef = db.collection("organisations").doc(ORG_ID);
    const codeRef = db.collection("orgCodes").doc(ORG_CODE);

    await assertFails(orgRef.delete());
    await assertFails(codeRef.delete());
    await assertFails(orgRef.collection("auditLog").doc("doc_auditLog_1").delete());
    await assertFails(orgRef.collection("schoolSignatures").doc("doc_schoolSignatures_1").delete());
    await assertFails(orgRef.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).delete());
    await assertFails(orgRef.collection("feeReceipts").doc("doc_feeReceipts_1").delete());
    await assertFails(orgRef.collection("marksheetRegisters").doc("doc_marksheetRegisters_1").delete());
    await assertFails(orgRef.collection("marksheetCounters").doc("doc_marksheetCounters_1").delete());
    await assertFails(orgRef.collection("members").doc(OWNER_UID).delete());
  }
});
