/**
 * Suite Live Sync Rules Emulator Tests:
 * Covers schools.institutionEnvironment, guardianLinks, suitePolicies/default,
 * communityPosts, videoRooms, studyResources, and crossSchoolPosts.
 */
const fs = require("node:fs");
const path = require("node:path");
const { test, before, after, beforeEach } = require("node:test");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const rulesPkgDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const firebaseCompat = require(require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })).default;
require(require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] }));
const FieldValue = firebaseCompat.firestore.FieldValue;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-suite-sync-rules";
const [EMULATOR_HOST, EMULATOR_PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const EMULATOR_PORT = parseInt(EMULATOR_PORT_STR, 10);

const ORG_ID = "org_suite_sync";
const SCHOOL_ID = "sch_main_1";
const OWNER_UID = "uid_owner";
const TEACHER_UID = "uid_teacher";
const DRIVER_UID = "uid_driver";
const PARENT_UID = "uid_parent";
const STRANGER_UID = "uid_stranger";

let testEnv;

function permsAll(level = "edit") {
  return {
    students: level,
    studentRegister: level,
    marks: level,
    coScholastic: level,
    reports: level,
    timetable: level,
    teachers: level,
    settings: level,
    members: level,
    fees: level,
    attendance: level,
    classDiary: level,
    sessionPromotion: level,
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: EMULATOR_HOST,
      port: EMULATOR_PORT,
      rules: fs.readFileSync(path.join(__dirname, "..", "firestore.rules"), "utf8"),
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
    await db.doc(`organisations/${ORG_ID}`).set({
      orgKey: ORG_ID,
      name: "Sunrise Academy",
      ownerUid: OWNER_UID,
      code: "SUN1",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set({
      uid: OWNER_UID,
      orgId: ORG_ID,
      name: "Principal",
      email: "owner@sunrise.in",
      role: "OWNER",
      status: "active",
      allSchools: true,
      schools: [SCHOOL_ID],
      permissions: permsAll("edit"),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await db.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).set({
      uid: TEACHER_UID,
      orgId: ORG_ID,
      name: "Teacher",
      email: "teacher@sunrise.in",
      role: "TEACHER",
      status: "active",
      allSchools: true,
      schools: [SCHOOL_ID],
      permissions: { ...permsAll("none"), marks: "edit", classDiary: "edit", students: "view" },
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await db.doc(`organisations/${ORG_ID}/members/${DRIVER_UID}`).set({
      uid: DRIVER_UID,
      orgId: ORG_ID,
      name: "Driver",
      email: "driver@sunrise.in",
      role: "DRIVER",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_ID],
      permissions: { ...permsAll("none"), transport: "edit" },
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await db.doc(`organisations/${ORG_ID}/guardianLinks/${PARENT_UID}`).set({
      uid: PARENT_UID,
      orgId: ORG_ID,
      active: true,
      updatedAt: FieldValue.serverTimestamp(),
    });
  });
});

test("Owner manages suitePolicies/default and school institutionEnvironment; non-owners cannot modify policies", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();

  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/suitePolicies/default`).set({
      allowTeachersCommunityPost: true,
      allowCrossSchoolNetwork: true,
      allowParentCommunityAccess: true,
      allowParentVideoPtm: true,
      allowParentOnlineFeeGateway: true,
      allowParentOfflineChess: true,
      allowParentChildWiki: true,
      allowTransportCommunityChat: true,
      allowTransportOfflineGame: true,
      studyToolsEnabled: true,
      uiPattern: "ROYAL_CAMPUS",
      announcementBanner: "PTM Saturday 9 AM",
      updatedByUid: OWNER_UID,
      updatedByName: "Principal",
      updatedAtMs: Date.now(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  await assertSucceeds(parentDb.doc(`organisations/${ORG_ID}/suitePolicies/default`).get());
  await assertFails(
    teacherDb.doc(`organisations/${ORG_ID}/suitePolicies/default`).set({
      allowTeachersCommunityPost: false,
      allowCrossSchoolNetwork: false,
      allowParentCommunityAccess: false,
      allowParentVideoPtm: false,
      allowParentOnlineFeeGateway: false,
      allowParentOfflineChess: false,
      allowParentChildWiki: false,
      allowTransportCommunityChat: false,
      allowTransportOfflineGame: false,
      studyToolsEnabled: false,
      uiPattern: "CLEAN_PAPER",
      announcementBanner: "Hack",
      updatedByUid: TEACHER_UID,
      updatedByName: "Teacher",
      updatedAtMs: Date.now(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/schools/${SCHOOL_ID}`).set({
      schoolKey: SCHOOL_ID,
      name: "Apex Coaching",
      mobile: "9999999999",
      email: "info@apex.in",
      address: "Main Road",
      logoBase64: "",
      active: true,
      classGroups: ["JEE Batches"],
      classes: ["JEE Morning Batch"],
      institutionEnvironment: "coaching",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
});

test("communityPosts, videoRooms, studyResources, and crossSchoolPosts enforce participant and schema safety", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const driverDb = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  // Teacher publishes live study flashcard tool -> Parent can read it
  await assertSucceeds(
    teacherDb.doc(`organisations/${ORG_ID}/studyResources/sr_1`).set({
      kind: "STUDY_CARD",
      title: "Newton Laws Revision",
      subjectOrRoute: "Physics",
      targetAudience: "PARENT",
      body: "F = m * a",
      quizOptions: ["F=ma", "F=m/a"],
      correctOptionIdx: 0,
      createdByUid: TEACHER_UID,
      createdByName: "Teacher",
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
  await assertSucceeds(parentDb.collection(`organisations/${ORG_ID}/studyResources`).get());
  await assertFails(strangerDb.collection(`organisations/${ORG_ID}/studyResources`).get());

  // Parent & Driver communicate inside communityPosts, stranger blocked
  await assertSucceeds(
    parentDb.doc(`organisations/${ORG_ID}/communityPosts/cp_1`).set({
      channel: "parents",
      groupTag: "Class 6",
      authorName: "Parent",
      authorRole: "Parent",
      authorUid: PARENT_UID,
      message: "Morning bus arrived on time.",
      likesCount: 0,
      isCrossSchool: false,
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
  await assertSucceeds(driverDb.collection(`organisations/${ORG_ID}/communityPosts`).get());
  await assertFails(strangerDb.collection(`organisations/${ORG_ID}/communityPosts`).get());

  // Video room must start with https://meet.jit.si/
  await assertFails(
    teacherDb.doc(`organisations/${ORG_ID}/videoRooms/vr_bad`).set({
      topic: "Bad Link",
      roomCode: "BAD_1",
      joinUrl: "https://evil.example.com/room",
      targetRole: "PARENT",
      createdByUid: TEACHER_UID,
      createdByName: "Teacher",
      active: true,
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
  await assertSucceeds(
    teacherDb.doc(`organisations/${ORG_ID}/videoRooms/vr_ok`).set({
      topic: "Parent PTM",
      roomCode: "SUN1_PTM_99",
      joinUrl: "https://meet.jit.si/StudySuite_SUN1_PTM_99",
      targetRole: "PARENT",
      createdByUid: TEACHER_UID,
      createdByName: "Teacher",
      active: true,
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  // Cross-school post requires org membership
  await assertSucceeds(
    teacherDb.doc(`crossSchoolPosts/net_1`).set({
      orgId: ORG_ID,
      schoolName: "Sunrise Academy",
      authorUid: TEACHER_UID,
      authorName: "Teacher",
      message: "Regional Science Olympiad registration open.",
      likesCount: 0,
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
  await assertFails(
    strangerDb.doc(`crossSchoolPosts/net_bad`).set({
      orgId: ORG_ID,
      schoolName: "Fake School",
      authorUid: STRANGER_UID,
      authorName: "Stranger",
      message: "Spam",
      likesCount: 0,
      createdAtMs: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    })
  );
});

test("guardianLinks self-link with proofChildKey is DENIED (must use registerParentSuiteAccess)", async () => {
  const existingChildKey = "child_sec1_existing";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/childSummaries/${existingChildKey}`).set({
      orgId: ORG_ID,
      childKey: existingChildKey,
      schoolId: SCHOOL_ID,
      status: "ACTIVE",
      guardianUids: [PARENT_UID],
      updatedAtMs: Date.now(),
    });
  });

  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // Random uid knowing an existing childKey cannot self-link via client write
  await assertFails(
    strangerDb.doc(`organisations/${ORG_ID}/guardianLinks/${STRANGER_UID}`).set({
      uid: STRANGER_UID,
      orgId: ORG_ID,
      active: true,
      proofChildKey: existingChildKey,
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  // Even an already-linked guardian cannot self-link/re-enable via client write
  await assertFails(
    parentDb.doc(`organisations/${ORG_ID}/guardianLinks/${PARENT_UID}`).set({
      uid: PARENT_UID,
      orgId: ORG_ID,
      active: true,
      proofChildKey: existingChildKey,
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  // Authorized staff write (4 fields, no proofChildKey) remains allowed
  await assertSucceeds(
    ownerDb.doc(`organisations/${ORG_ID}/guardianLinks/${STRANGER_UID}`).set({
      uid: STRANGER_UID,
      orgId: ORG_ID,
      active: false,
      updatedAt: FieldValue.serverTimestamp(),
    })
  );

  // Disabled guardianLinks (active: false) MUST be DENIED across communityPosts, videoRooms & studyResources
  await assertFails(
    strangerDb.doc(`organisations/${ORG_ID}/communityPosts/p_disabled_chk`).get()
  );
  await assertFails(
    strangerDb.doc(`organisations/${ORG_ID}/videoRooms/v_disabled_chk`).get()
  );
  await assertFails(
    strangerDb.doc(`organisations/${ORG_ID}/studyResources/s_disabled_chk`).get()
  );
});
