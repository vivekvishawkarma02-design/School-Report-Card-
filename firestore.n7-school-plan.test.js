/**
 * Task N7 Firestore Security Rules Tests (Set C School Plans, Owner-only subscription/current doc,
 * active-child count cache updates, auditLog 'schoolPlan', and Remote Config trial/cap fields).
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

const serverTimestamp = () => firebaseCompat.firestore.FieldValue.serverTimestamp();
const Timestamp = firebaseCompat.firestore.Timestamp;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_n7_demo";
const OWNER_UID = "uid_owner_n7";
const ADMIN_UID = "uid_admin_n7";
const TEACHER_UID = "uid_teacher_n7";
const APP_OWNER_UID = "uid_app_owner";
const APP_OWNER_EMAIL = "vivekvishawkarma02@gmail.com";

function pastTimestamp(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

const DEFAULT_PERMS = {
  students: "edit",
  marks: "edit",
  coScholastic: "edit",
  reports: "edit",
  members: "edit",
  settings: "edit",
  teachers: "edit",
  timetable: "edit",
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
};

function baseMemberDoc(uid, role) {
  const ts = pastTimestamp(5000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9876543210",
    role,
    status: "active",
    allSchools: true,
    schools: [],
    permissions: DEFAULT_PERMS,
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

let orgCreatedAtMs = Date.now() - 60_000;

function baseOrgDoc() {
  const ts = Timestamp.fromMillis(orgCreatedAtMs);
  return {
    name: "N7 Demo School",
    code: "n7-demo-01",
    ownerUid: OWNER_UID,
    contactMobile: "9876543210",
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
  };
}

let testEnv;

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  orgCreatedAtMs = Date.now() - 60_000;
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}`).set(baseOrgDoc());
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(baseMemberDoc(OWNER_UID, "OWNER"));
    await db.doc(`organisations/${ORG_ID}/members/${ADMIN_UID}`).set(baseMemberDoc(ADMIN_UID, "ADMIN"));
    await db.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).set(baseMemberDoc(TEACHER_UID, "TEACHER"));
  });
});

test("1. Owner can initialize free/trial subscription/current doc and update count cache only", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "owner@school.test", email_verified: true }).firestore();
  const docRef = ownerDb.doc(`organisations/${ORG_ID}/subscription/current`);
  const validTrialEnd = orgCreatedAtMs + 7 * 86_400_000;

  await assertSucceeds(
    docRef.set({
      planId: "aarambh",
      state: "TRIAL_7D",
      activeChildCount: 142,
      countedAtMs: Date.now(),
      trialEndsAtMs: validTrialEnd,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    })
  );

  // Owner can read own org's plan document
  const snap = await assertSucceeds(docRef.get());
  assert.equal(snap.data().planId, "aarambh");

  // Owner can refresh activeChildCount cache only
  await assertSucceeds(
    docRef.update({
      activeChildCount: 195,
      countedAtMs: Date.now(),
      updatedAt: serverTimestamp(),
    })
  );

  // Owner CANNOT self-escalate to paid plan or ACTIVE_PAID state or custom expiresAtMs
  await assertFails(
    docRef.update({
      planId: "vikas",
      state: "ACTIVE_PAID",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    docRef.update({
      state: "ACTIVE_PAID",
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    docRef.update({
      expiresAtMs: Date.now() + 30 * 86_400_000,
      updatedAt: serverTimestamp(),
    })
  );
});

test("2. Owner cannot create paid subscription/current doc or backdate trial beyond 8 days", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "owner@school.test", email_verified: true }).firestore();
  const docRef = ownerDb.doc(`organisations/${ORG_ID}/subscription/current`);

  // Paid planId blocked on create
  await assertFails(
    docRef.set({
      planId: "vikas",
      state: "ACTIVE_PAID",
      activeChildCount: 10,
      countedAtMs: Date.now(),
      trialEndsAtMs: orgCreatedAtMs + 7 * 86_400_000,
      updatedAt: serverTimestamp(),
    })
  );

  // Trial window > orgCreatedAt + 8 days blocked
  await assertFails(
    docRef.set({
      planId: "aarambh",
      state: "TRIAL_7D",
      activeChildCount: 10,
      countedAtMs: Date.now(),
      trialEndsAtMs: orgCreatedAtMs + 30 * 86_400_000,
      updatedAt: serverTimestamp(),
    })
  );

  // Other docIds besides 'current' are blocked
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/subscription/other`).set({
      planId: "aarambh",
      state: "FREE",
      activeChildCount: 0,
      countedAtMs: Date.now(),
      trialEndsAtMs: orgCreatedAtMs,
      updatedAt: serverTimestamp(),
    })
  );
});

test("3. Non-owner members (ADMIN and TEACHER) cannot read, list, create, or update subscription/current", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "admin@school.test", email_verified: true }).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID, { email: "teacher@school.test", email_verified: true }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/subscription/current`).set({
      planId: "aarambh",
      state: "TRIAL_7D",
      activeChildCount: 50,
      countedAtMs: Date.now(),
      trialEndsAtMs: orgCreatedAtMs + 7 * 86_400_000,
      updatedAt: Timestamp.fromMillis(Date.now()),
    });
  });

  await assertFails(adminDb.doc(`organisations/${ORG_ID}/subscription/current`).get());
  await assertFails(teacherDb.doc(`organisations/${ORG_ID}/subscription/current`).get());
  await assertFails(adminDb.collection(`organisations/${ORG_ID}/subscription`).get());
  await assertFails(
    adminDb.doc(`organisations/${ORG_ID}/subscription/current`).update({
      activeChildCount: 51,
      countedAtMs: Date.now(),
      updatedAt: serverTimestamp(),
    })
  );
  await assertFails(
    teacherDb.doc(`organisations/${ORG_ID}/subscription/current`).update({
      activeChildCount: 51,
      countedAtMs: Date.now(),
      updatedAt: serverTimestamp(),
    })
  );
});

test("4. auditLog accepts schoolPlan targetType and appConfig/adsConfig validates planTrialDays & aseemInternalCap", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "owner@school.test", email_verified: true }).firestore();
  const appOwnerDb = testEnv.authenticatedContext(APP_OWNER_UID, { email: APP_OWNER_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    ownerDb.collection(`organisations/${ORG_ID}/auditLog`).doc("log_plan_1").set({
      actorUid: OWNER_UID,
      actorName: "Owner",
      action: "INIT_ORG_PLAN",
      targetType: "schoolPlan",
      targetId: "current",
      summary: "Initialized org plan (TRIAL_7D, activeChildren=120)",
      createdAt: serverTimestamp(),
    })
  );

  // App owner can configure Remote Config planTrialDays & aseemInternalCap
  await assertSucceeds(
    appOwnerDb.doc("appConfig/adsConfig").set({
      globalEnabled: true,
      planTrialDays: 7,
      aseemInternalCap: 3000,
      updatedAt: serverTimestamp(),
      updatedByEmail: APP_OWNER_EMAIL,
    })
  );

  // Invalid bounds rejected
  await assertFails(
    appOwnerDb.doc("appConfig/adsConfig").set({
      globalEnabled: true,
      planTrialDays: 7,
      aseemInternalCap: 500,
      updatedAt: serverTimestamp(),
      updatedByEmail: APP_OWNER_EMAIL,
    })
  );
  await assertFails(
    appOwnerDb.doc("appConfig/adsConfig").set({
      globalEnabled: true,
      planTrialDays: 999,
      aseemInternalCap: 3000,
      updatedAt: serverTimestamp(),
      updatedByEmail: APP_OWNER_EMAIL,
    })
  );

  // Org owner cannot mutate appConfig/adsConfig
  await assertFails(
    ownerDb.doc("appConfig/adsConfig").set({
      globalEnabled: false,
      planTrialDays: 365,
      aseemInternalCap: 50000,
      updatedAt: serverTimestamp(),
    })
  );
});

test("5. N8 Play Billing fields cannot be spoofed by Owner and subscriptionPurchaseLocks is blocked for all clients", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "owner@school.test", email_verified: true }).firestore();
  const otherOwnerDb = testEnv.authenticatedContext("uid_other_owner", { email: "other@school.test", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "admin@school.test", email_verified: true }).firestore();
  const docRef = ownerDb.doc(`organisations/${ORG_ID}/subscription/current`);

  // Client cannot create a doc spoofing N8 billing fields
  await assertFails(
    docRef.set({
      planId: "vikas",
      state: "ACTIVE_PAID",
      productId: "school_plan_vikas",
      basePlanId: "yearly",
      expiryTimeMs: Date.now() + 365 * 86_400_000,
      autoRenewing: true,
      purchaseTokenHash: "fake_hash",
      verifiedAtMs: Date.now(),
      latestOrderId: "GPA.FAKE",
      overLimit: false,
      activeChildCount: 250,
      countedAtMs: Date.now(),
      trialEndsAtMs: orgCreatedAtMs + 7 * 86_400_000,
      updatedAt: serverTimestamp(),
    })
  );

  // Seed server-written ACTIVE_PAID doc via admin context
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}/subscription/current`).set({
      planId: "vikas",
      state: "ACTIVE_PAID",
      productId: "school_plan_vikas",
      basePlanId: "monthly",
      expiryTimeMs: Date.now() + 30 * 86_400_000,
      autoRenewing: true,
      purchaseTokenHash: "sha256_abc123",
      verifiedAtMs: Date.now(),
      latestOrderId: "GPA.1111-2222",
      overLimit: false,
      activeChildCount: 240,
      countedAtMs: Date.now() - 10_000,
      trialEndsAtMs: orgCreatedAtMs + 7 * 86_400_000,
    });
    await db.doc("subscriptionPurchaseLocks/sha256_abc123").set({
      orgId: ORG_ID,
      productId: "school_plan_vikas",
      status: "active",
    });
  });

  // Owner CAN still refresh activeChildCount cache on server-verified ACTIVE_PAID doc
  await assertSucceeds(
    docRef.update({
      activeChildCount: 260,
      countedAtMs: Date.now(),
      updatedAt: serverTimestamp(),
    })
  );

  // Owner CANNOT spoof N8 billing fields on update
  await assertFails(docRef.update({ productId: "school_plan_aseem" }));
  await assertFails(docRef.update({ basePlanId: "yearly" }));
  await assertFails(docRef.update({ latestOrderId: "GPA.SPOOF" }));
  await assertFails(docRef.update({ purchaseTokenHash: "spoof_hash" }));
  await assertFails(docRef.update({ overLimit: false, planId: "aseem" }));
  await assertFails(docRef.update({ expiryTimeMs: Date.now() + 999 * 86_400_000 }));

  // Another org's owner cannot read/update this org's subscription/current
  await assertFails(otherOwnerDb.doc(`organisations/${ORG_ID}/subscription/current`).get());

  // subscriptionPurchaseLocks is strictly locked down from all clients
  await assertFails(ownerDb.doc("subscriptionPurchaseLocks/sha256_abc123").get());
  await assertFails(ownerDb.doc("subscriptionPurchaseLocks/new_hash").set({ orgId: ORG_ID }));
  await assertFails(adminDb.doc("subscriptionPurchaseLocks/sha256_abc123").get());
});

