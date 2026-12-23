/**
 * TASK ORG-CODE-2 — Firestore Rules Emulator Tests for Single Immutable 8-Character Alias Code.
 *
 * Covers:
 *  - Owner atomic alias creation (`organisations/{O}.aliasCode` + `orgCodes/{aliasCode}` 4-field doc)
 *  - Denies orphan `orgCodes/{alias}` without `organisations/{O}.aliasCode`
 *  - Denies non-owner (ADMIN, TEACHER, outsider) creating or deleting an alias code
 *  - Denies cross-org hijack in both directions (claiming another org's primary or alias code)
 *  - Denies second alias code (immutable set-once policy)
 *  - Denies alias creation on already short (`<= 8` char) org codes
 *  - Denies ownership transfer that omits `orgCodes/{aliasCode}.ownerUid` update
 *  - Allows atomic ownership transfer updating both primary and alias `orgCodes` docs
 *  - Legacy primary code lookup continues returning the same `orgId`
 *  - `orgCodes` `allow list: if false` preserved
 *  - Owner-only delete of alias code
 *
 * Run via:
 *   firebase emulators:exec --only firestore --project demo-no-project \
 *     'node --test tests/firestore.org-code-alias.test.js'
 */

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const path = require("node:path");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_LEGACY = "org_legacy_1";
const LEGACY_CODE = "samplelegacyschool001orgcode";
const ALIAS_CODE = "ab123456";
const SECOND_ALIAS_CODE = "cd234567";

const ORG_SHORT = "org_short_2";
const SHORT_CODE = "k1234567";

const ORG_OTHER = "org_other_3";
const OTHER_CODE = "sampleotherschool00000003code";
const OTHER_ALIAS = "ef345678";

const OWNER_1 = "owner_uid_1";
const OWNER_2 = "owner_uid_2";
const OWNER_3 = "owner_uid_3";
const NEW_OWNER_1 = "new_owner_uid_1";
const ADMIN_1 = "admin_uid_1";
const TEACHER_1 = "teacher_uid_1";
const OUTSIDER = "outsider_uid_1";

let testEnv;

function makePerms(level = "edit") {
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

function makeOrgDoc(code, ownerUid, name, ts, extra = {}) {
  return {
    code,
    name,
    ownerUid,
    contactMobile: "",
    contactEmail: "",
    settings: {
      currentSession: "2026-27",
      sessionsCsv: "2026-27",
      passPercent: 33,
      showPhotoAndAdmOnAnnual: true,
      showClassRank: false,
      lastBackupEpochMs: 0,
    },
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

function makeOrgCodeDoc(orgId, name, ownerUid, ts) {
  return { orgId, name, ownerUid, createdAt: ts };
}

function makeMemberDoc(uid, role, ts) {
  const isOwnerOrAdmin = role === "OWNER" || role === "ADMIN";
  return {
    uid,
    name: `Member ${uid}`,
    role,
    status: "active",
    allSchools: isOwnerOrAdmin,
    schools: isOwnerOrAdmin ? [] : ["sch_1"],
    permissions: makePerms(isOwnerOrAdmin ? "edit" : "view"),
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rulesPath = path.join(__dirname, "..", "firestore.rules");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync(rulesPath, "utf8"),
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

    // Legacy org (> 8 char primary code, no alias yet)
    await db.doc(`organisations/${ORG_LEGACY}`).set(
      makeOrgDoc(LEGACY_CODE, OWNER_1, "Legacy Public School", ts)
    );
    await db.doc(`orgCodes/${LEGACY_CODE}`).set(
      makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, ts)
    );
    await db.doc(`organisations/${ORG_LEGACY}/members/${OWNER_1}`).set(makeMemberDoc(OWNER_1, "OWNER", ts));
    await db.doc(`organisations/${ORG_LEGACY}/members/${ADMIN_1}`).set(makeMemberDoc(ADMIN_1, "ADMIN", ts));
    await db.doc(`organisations/${ORG_LEGACY}/members/${TEACHER_1}`).set(makeMemberDoc(TEACHER_1, "TEACHER", ts));
    await db.doc(`organisations/${ORG_LEGACY}/members/${NEW_OWNER_1}`).set(makeMemberDoc(NEW_OWNER_1, "ADMIN", ts));

    // Short-code org (8 char primary code — ineligible for alias)
    await db.doc(`organisations/${ORG_SHORT}`).set(
      makeOrgDoc(SHORT_CODE, OWNER_2, "Short Code School", ts)
    );
    await db.doc(`orgCodes/${SHORT_CODE}`).set(
      makeOrgCodeDoc(ORG_SHORT, "Short Code School", OWNER_2, ts)
    );
    await db.doc(`organisations/${ORG_SHORT}/members/${OWNER_2}`).set(makeMemberDoc(OWNER_2, "OWNER", ts));

    // Second legacy org that already has an alias
    await db.doc(`organisations/${ORG_OTHER}`).set(
      makeOrgDoc(OTHER_CODE, OWNER_3, "Other Legacy School", ts, { aliasCode: OTHER_ALIAS })
    );
    await db.doc(`orgCodes/${OTHER_CODE}`).set(
      makeOrgCodeDoc(ORG_OTHER, "Other Legacy School", OWNER_3, ts)
    );
    await db.doc(`orgCodes/${OTHER_ALIAS}`).set(
      makeOrgCodeDoc(ORG_OTHER, "Other Legacy School", OWNER_3, ts)
    );
    await db.doc(`organisations/${ORG_OTHER}/members/${OWNER_3}`).set(makeMemberDoc(OWNER_3, "OWNER", ts));
  });
});

test("ALLOWS owner atomic alias creation and keeps legacy code resolving to same orgId", async () => {
  const db = testEnv.authenticatedContext(OWNER_1).firestore();
  const now = new Date();
  const batch = db.batch();
  batch.set(
    db.doc(`orgCodes/${ALIAS_CODE}`),
    makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, now)
  );
  batch.update(db.doc(`organisations/${ORG_LEGACY}`), {
    aliasCode: ALIAS_CODE,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  const aliasSnap = await assertSucceeds(db.doc(`orgCodes/${ALIAS_CODE}`).get());
  const legacySnap = await assertSucceeds(db.doc(`orgCodes/${LEGACY_CODE}`).get());
  if (aliasSnap.data().orgId !== ORG_LEGACY || legacySnap.data().orgId !== ORG_LEGACY) {
    throw new Error("Both alias and legacy codes must resolve to the same orgId");
  }
});

test("DENIES orphan orgCodes alias doc without matching organisations.aliasCode update", async () => {
  const db = testEnv.authenticatedContext(OWNER_1).firestore();
  await assertFails(
    db.doc(`orgCodes/${ALIAS_CODE}`).set(
      makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, new Date())
    )
  );
});

test("DENIES non-owner ADMIN, TEACHER, and outsider from creating alias code", async () => {
  const now = new Date();
  for (const uid of [ADMIN_1, TEACHER_1, OUTSIDER]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    const batch = db.batch();
    batch.set(
      db.doc(`orgCodes/${ALIAS_CODE}`),
      makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", uid, now)
    );
    batch.update(db.doc(`organisations/${ORG_LEGACY}`), {
      aliasCode: ALIAS_CODE,
      updatedAt: now,
    });
    await assertFails(batch.commit(), `Expected ${uid} to be denied alias creation`);
  }
});

test("DENIES cross-org hijack in both directions (claiming another org's primary or alias code)", async () => {
  const db1 = testEnv.authenticatedContext(OWNER_1).firestore();
  const now = new Date();

  // Attempt to claim ORG_OTHER's existing aliasCode
  const hijackAlias = db1.batch();
  hijackAlias.set(
    db1.doc(`orgCodes/${OTHER_ALIAS}`),
    makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, now)
  );
  hijackAlias.update(db1.doc(`organisations/${ORG_LEGACY}`), {
    aliasCode: OTHER_ALIAS,
    updatedAt: now,
  });
  await assertFails(hijackAlias.commit());

  // Attempt to claim ORG_SHORT's primary code as alias
  const hijackPrimary = db1.batch();
  hijackPrimary.set(
    db1.doc(`orgCodes/${SHORT_CODE}`),
    makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, now)
  );
  hijackPrimary.update(db1.doc(`organisations/${ORG_LEGACY}`), {
    aliasCode: SHORT_CODE,
    updatedAt: now,
  });
  await assertFails(hijackPrimary.commit());

  // Attempt to create alias pointing to ORG_OTHER's orgId
  await assertFails(
    db1.doc(`orgCodes/${ALIAS_CODE}`).set(
      makeOrgCodeDoc(ORG_OTHER, "Other Legacy School", OWNER_1, now)
    )
  );
});

test("DENIES creating a second alias code (immutable set-once policy)", async () => {
  const db3 = testEnv.authenticatedContext(OWNER_3).firestore();
  const now = new Date();
  const batch = db3.batch();
  batch.set(
    db3.doc(`orgCodes/${SECOND_ALIAS_CODE}`),
    makeOrgCodeDoc(ORG_OTHER, "Other Legacy School", OWNER_3, now)
  );
  batch.update(db3.doc(`organisations/${ORG_OTHER}`), {
    aliasCode: SECOND_ALIAS_CODE,
    updatedAt: now,
  });
  await assertFails(batch.commit());

  // Also deny changing aliasCode alone
  await assertFails(
    db3.doc(`organisations/${ORG_OTHER}`).update({
      aliasCode: SECOND_ALIAS_CODE,
      updatedAt: now,
    })
  );
});

test("DENIES alias creation on short (<= 8 char) primary code org", async () => {
  const db2 = testEnv.authenticatedContext(OWNER_2).firestore();
  const now = new Date();
  const batch = db2.batch();
  batch.set(
    db2.doc(`orgCodes/${ALIAS_CODE}`),
    makeOrgCodeDoc(ORG_SHORT, "Short Code School", OWNER_2, now)
  );
  batch.update(db2.doc(`organisations/${ORG_SHORT}`), {
    aliasCode: ALIAS_CODE,
    updatedAt: now,
  });
  await assertFails(batch.commit());
});

test("DENIES ownership transfer omitting orgCodes/{aliasCode}.ownerUid and ALLOWS atomic transfer with both", async () => {
  const db = testEnv.authenticatedContext(OWNER_1).firestore();
  const now = new Date();

  // First create valid alias for ORG_LEGACY
  const setup = db.batch();
  setup.set(db.doc(`orgCodes/${ALIAS_CODE}`), makeOrgCodeDoc(ORG_LEGACY, "Legacy Public School", OWNER_1, now));
  setup.update(db.doc(`organisations/${ORG_LEGACY}`), { aliasCode: ALIAS_CODE, updatedAt: now });
  await assertSucceeds(setup.commit());

  // Transfer missing orgCodes/{ALIAS_CODE}.ownerUid -> DENY
  const badTransfer = db.batch();
  badTransfer.update(db.doc(`organisations/${ORG_LEGACY}`), { ownerUid: NEW_OWNER_1, updatedAt: now });
  badTransfer.update(db.doc(`orgCodes/${LEGACY_CODE}`), { ownerUid: NEW_OWNER_1 });
  badTransfer.update(db.doc(`organisations/${ORG_LEGACY}/members/${NEW_OWNER_1}`), { role: "OWNER", updatedAt: now });
  badTransfer.update(db.doc(`organisations/${ORG_LEGACY}/members/${OWNER_1}`), { role: "OTHER", updatedAt: now });
  await assertFails(badTransfer.commit());

  // Transfer updating BOTH primary and alias orgCodes -> ALLOW
  const goodTransfer = db.batch();
  goodTransfer.update(db.doc(`organisations/${ORG_LEGACY}`), { ownerUid: NEW_OWNER_1, updatedAt: now });
  goodTransfer.update(db.doc(`orgCodes/${LEGACY_CODE}`), { ownerUid: NEW_OWNER_1 });
  goodTransfer.update(db.doc(`orgCodes/${ALIAS_CODE}`), { ownerUid: NEW_OWNER_1 });
  goodTransfer.update(db.doc(`organisations/${ORG_LEGACY}/members/${NEW_OWNER_1}`), { role: "OWNER", updatedAt: now });
  goodTransfer.update(db.doc(`organisations/${ORG_LEGACY}/members/${OWNER_1}`), { role: "OTHER", updatedAt: now });
  await assertSucceeds(goodTransfer.commit());
});

test("PRESERVES allow list: if false on orgCodes and Owner-only delete", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_3).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_1).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER).firestore();

  await assertFails(ownerDb.collection("orgCodes").get());
  await assertFails(outsiderDb.doc(`orgCodes/${OTHER_ALIAS}`).delete());
  await assertFails(adminDb.doc(`orgCodes/${OTHER_ALIAS}`).delete());
  await assertSucceeds(ownerDb.doc(`orgCodes/${OTHER_ALIAS}`).delete());
});
