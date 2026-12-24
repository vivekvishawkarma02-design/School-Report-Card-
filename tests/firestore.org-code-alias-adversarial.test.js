/**
 * TASK ORG-CODE-2b — Adversarial Firestore Rules Emulator Probes for Single Immutable Alias Code.
 *
 * Covers all 13 required adversarial checks (expected = DENY unless ALLOW explicitly noted):
 *  1. Alias on another school's existing primary code (both directions)
 *  2. Alias on another school's existing alias code
 *  3. Alias on a school whose primary code is <= 8 chars (8 chars and 6 chars)
 *  4. Alias set a second time, changed, or removed (deleted field)
 *  5. Alias set by ADMIN, TEACHER, sessionPromotion staff, or outsider
 *  6. Invalid alias shapes: 7 chars, 9 chars, uppercase, i/o, digits-only, letters-only, hyphen, alias == primary
 *  7. Split-batch: org.aliasCode updated without orgCodes/{alias}, or orgCodes/{alias} created without org.aliasCode
 *  8. Cross-org orgCodes/{alias}: wrong orgId or wrong ownerUid
 *  9. Sending aliasCode during org create
 * 10. Ownership transfer: alias school without alias ownerUid update (DENY), with alias update (ALLOW), legacy non-alias school (ALLOW)
 * 11. orgCodes/{alias} delete by non-owner (DENY), owner (ALLOW), list (DENY)
 * 12. Legacy school without aliasCode field: settings update, sessionPromotion settings update, ownership transfer (ALLOW/DENY preserved)
 * 13. Parent/Transport lookup: orgCodes/{primary} and orgCodes/{alias} get return same orgId when signed in (ALLOW), unauthenticated (DENY)
 *
 * Run via:
 *   NODE_PATH=/tmp/org-code-2b-emu/node_modules FIRESTORE_EMULATOR_HOST=127.0.0.1:8099 \
 *     GCP_PROJECT=demo-no-project node --test --test-concurrency=1 tests/firestore.org-code-alias-adversarial.test.js
 */

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8099"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_A = "org_adv_a";
const CODE_A = "samplelegacyadvschool000a";
const ALIAS_A_NEW = "ab123456";

const ORG_B = "org_adv_b";
const CODE_B = "samplelegacyadvschool000b";
const ALIAS_B = "cd234567";

const ORG_SHORT_8 = "org_adv_short8";
const CODE_SHORT_8 = "k1234567";

const ORG_SHORT_6 = "org_adv_short6";
const CODE_SHORT_6 = "m12345";

const OWNER_A = "adv_owner_a";
const OWNER_B = "adv_owner_b";
const OWNER_S8 = "adv_owner_s8";
const OWNER_S6 = "adv_owner_s6";
const NEW_OWNER_A = "adv_new_owner_a";
const NEW_OWNER_B = "adv_new_owner_b";
const ADMIN_A = "adv_admin_a";
const TEACHER_A = "adv_teacher_a";
const PROMO_STAFF_A = "adv_promo_staff_a";
const SETTINGS_STAFF_A = "adv_settings_staff_a";
const OUTSIDER = "adv_outsider";
const PARENT_USER = "adv_parent";
const DRIVER_USER = "adv_driver";

let testEnv;

function makePerms(overrides = {}) {
  return {
    students: "none",
    studentRegister: "none",
    marks: "none",
    coScholastic: "none",
    reports: "none",
    timetable: "none",
    teachers: "none",
    settings: "none",
    members: "none",
    fees: "none",
    attendance: "none",
    classDiary: "none",
    sessionPromotion: "none",
    ...overrides,
  };
}

function makeOrgDoc(code, ownerUid, name, ts, extra = {}) {
  return {
    code,
    name,
    ownerUid,
    contactMobile: "9876543210",
    contactEmail: "demo@example.com",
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

function makeMemberDoc(uid, role, ts, perms = {}) {
  const isAll = role === "OWNER" || role === "ADMIN";
  return {
    uid,
    name: `Member ${uid}`,
    role,
    status: "active",
    allSchools: isAll,
    schools: isAll ? [] : ["sch_1"],
    permissions: makePerms(perms),
    createdAt: ts,
    updatedAt: ts,
  };
}

function trySetAliasBatch(db, orgId, orgName, ownerUid, aliasCode, now) {
  const b = db.batch();
  b.set(db.doc(`orgCodes/${aliasCode}`), makeOrgCodeDoc(orgId, orgName, ownerUid, now));
  b.update(db.doc(`organisations/${orgId}`), { aliasCode, updatedAt: now });
  return b.commit();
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

    // ORG_A: legacy org WITHOUT aliasCode field
    await db.doc(`organisations/${ORG_A}`).set(makeOrgDoc(CODE_A, OWNER_A, "Adv School A", ts));
    await db.doc(`orgCodes/${CODE_A}`).set(makeOrgCodeDoc(ORG_A, "Adv School A", OWNER_A, ts));
    await db.doc(`organisations/${ORG_A}/members/${OWNER_A}`).set(makeMemberDoc(OWNER_A, "OWNER", ts, { settings: "edit", sessionPromotion: "edit", members: "edit" }));
    await db.doc(`organisations/${ORG_A}/members/${ADMIN_A}`).set(makeMemberDoc(ADMIN_A, "ADMIN", ts, { settings: "edit", sessionPromotion: "edit", members: "edit" }));
    await db.doc(`organisations/${ORG_A}/members/${TEACHER_A}`).set(makeMemberDoc(TEACHER_A, "TEACHER", ts));
    await db.doc(`organisations/${ORG_A}/members/${PROMO_STAFF_A}`).set(makeMemberDoc(PROMO_STAFF_A, "OFFICE_OPERATOR", ts, { sessionPromotion: "edit" }));
    await db.doc(`organisations/${ORG_A}/members/${SETTINGS_STAFF_A}`).set(makeMemberDoc(SETTINGS_STAFF_A, "OFFICE_OPERATOR", ts, { settings: "edit" }));
    await db.doc(`organisations/${ORG_A}/members/${NEW_OWNER_A}`).set(makeMemberDoc(NEW_OWNER_A, "ADMIN", ts, { settings: "edit" }));

    // ORG_B: legacy org WITH existing alias ALIAS_B
    await db.doc(`organisations/${ORG_B}`).set(makeOrgDoc(CODE_B, OWNER_B, "Adv School B", ts, { aliasCode: ALIAS_B }));
    await db.doc(`orgCodes/${CODE_B}`).set(makeOrgCodeDoc(ORG_B, "Adv School B", OWNER_B, ts));
    await db.doc(`orgCodes/${ALIAS_B}`).set(makeOrgCodeDoc(ORG_B, "Adv School B", OWNER_B, ts));
    await db.doc(`organisations/${ORG_B}/members/${OWNER_B}`).set(makeMemberDoc(OWNER_B, "OWNER", ts, { settings: "edit", sessionPromotion: "edit", members: "edit" }));
    await db.doc(`organisations/${ORG_B}/members/${NEW_OWNER_B}`).set(makeMemberDoc(NEW_OWNER_B, "ADMIN", ts, { settings: "edit" }));

    // ORG_SHORT_8: 8-char primary code (no alias)
    await db.doc(`organisations/${ORG_SHORT_8}`).set(makeOrgDoc(CODE_SHORT_8, OWNER_S8, "Adv Short 8", ts));
    await db.doc(`orgCodes/${CODE_SHORT_8}`).set(makeOrgCodeDoc(ORG_SHORT_8, "Adv Short 8", OWNER_S8, ts));
    await db.doc(`organisations/${ORG_SHORT_8}/members/${OWNER_S8}`).set(makeMemberDoc(OWNER_S8, "OWNER", ts, { settings: "edit" }));

    // ORG_SHORT_6: 6-char primary code (no alias)
    await db.doc(`organisations/${ORG_SHORT_6}`).set(makeOrgDoc(CODE_SHORT_6, OWNER_S6, "Adv Short 6", ts));
    await db.doc(`orgCodes/${CODE_SHORT_6}`).set(makeOrgCodeDoc(ORG_SHORT_6, "Adv Short 6", OWNER_S6, ts));
    await db.doc(`organisations/${ORG_SHORT_6}/members/${OWNER_S6}`).set(makeMemberDoc(OWNER_S6, "OWNER", ts, { settings: "edit" }));
  });
});

test("Probe 1: DENY alias claiming another school's primary code (both directions)", async () => {
  const now = new Date();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const dbS8 = testEnv.authenticatedContext(OWNER_S8).firestore();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();

  // Direction A -> ORG_SHORT_8's valid 8-char primary code
  await assertFails(trySetAliasBatch(dbA, ORG_A, "Adv School A", OWNER_A, CODE_SHORT_8, now));
  // Direction A -> ORG_B's legacy primary code
  await assertFails(trySetAliasBatch(dbA, ORG_A, "Adv School A", OWNER_A, CODE_B, now));
  // Direction B -> ORG_A's legacy primary code
  await assertFails(trySetAliasBatch(dbB, ORG_B, "Adv School B", OWNER_B, CODE_A, now));
  // Direction S8 -> ORG_A's legacy primary code
  await assertFails(trySetAliasBatch(dbS8, ORG_SHORT_8, "Adv Short 8", OWNER_S8, CODE_A, now));
});

test("Probe 2: DENY alias claiming another school's existing alias code", async () => {
  const now = new Date();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  await assertFails(trySetAliasBatch(dbA, ORG_A, "Adv School A", OWNER_A, ALIAS_B, now));
});

test("Probe 3: DENY alias on schools with primary code <= 8 chars (8 chars and 6 chars)", async () => {
  const now = new Date();
  const dbS8 = testEnv.authenticatedContext(OWNER_S8).firestore();
  const dbS6 = testEnv.authenticatedContext(OWNER_S6).firestore();
  await assertFails(trySetAliasBatch(dbS8, ORG_SHORT_8, "Adv Short 8", OWNER_S8, "ef345678", now));
  await assertFails(trySetAliasBatch(dbS6, ORG_SHORT_6, "Adv Short 6", OWNER_S6, "gh456789", now));
});

test("Probe 4: DENY setting second alias, changing alias, or removing aliasCode field", async () => {
  const now = new Date();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();

  // Second alias via atomic batch
  await assertFails(trySetAliasBatch(dbB, ORG_B, "Adv School B", OWNER_B, "jk567890", now));
  // Changing aliasCode directly
  await assertFails(dbB.doc(`organisations/${ORG_B}`).update({ aliasCode: "jk567890", updatedAt: now }));
  // Removing aliasCode field via set-without-field
  await assertFails(dbB.doc(`organisations/${ORG_B}`).set(makeOrgDoc(CODE_B, OWNER_B, "Adv School B", now)));
  // Clearing aliasCode to empty string
  await assertFails(dbB.doc(`organisations/${ORG_B}`).update({ aliasCode: "", updatedAt: now }));
});

test("Probe 5: DENY alias creation by ADMIN, TEACHER, sessionPromotion staff, and outsider", async () => {
  const now = new Date();
  for (const uid of [ADMIN_A, TEACHER_A, PROMO_STAFF_A, SETTINGS_STAFF_A, OUTSIDER]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(trySetAliasBatch(db, ORG_A, "Adv School A", uid, ALIAS_A_NEW, now), `Expected ${uid} denied`);
  }
});

test("Probe 6: DENY invalid alias shapes (7/9 chars, uppercase, i/o, digits-only, letters-only, hyphen, ==primary)", async () => {
  const now = new Date();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const badShapes = [
    ["7_chars", "ab12345"],
    ["9_chars", "ab1234567"],
    ["uppercase", "AB123456"],
    ["letter_i", "ai123456"],
    ["letter_o", "ao123456"],
    ["first_i", "ia123456"],
    ["first_o", "oa123456"],
    ["digits_only", "12345678"],
    ["letters_only", "abcdefgh"],
    ["hyphen", "ab-12345"],
    ["equals_primary", CODE_A],
    ["three_letters", "abc12345"],
  ];
  for (const [label, candidate] of badShapes) {
    await assertFails(
      trySetAliasBatch(dbA, ORG_A, "Adv School A", OWNER_A, candidate, now),
      `Expected bad shape ${label} (${candidate}) to be DENIED`
    );
  }
});

test("Probe 7: DENY split-batch (org.aliasCode without orgCodes doc, or orgCodes doc without org.aliasCode)", async () => {
  const now = new Date();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();

  // Only org.aliasCode updated (no orgCodes doc)
  await assertFails(dbA.doc(`organisations/${ORG_A}`).update({ aliasCode: ALIAS_A_NEW, updatedAt: now }));
  // Only orgCodes/{alias} created (no org.aliasCode)
  await assertFails(dbA.doc(`orgCodes/${ALIAS_A_NEW}`).set(makeOrgCodeDoc(ORG_A, "Adv School A", OWNER_A, now)));
});

test("Probe 8: DENY orgCodes/{alias} with wrong orgId or wrong ownerUid", async () => {
  const now = new Date();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();

  // Wrong orgId (pointing at ORG_B while updating ORG_A)
  const bWrongOrg = dbA.batch();
  bWrongOrg.set(dbA.doc(`orgCodes/${ALIAS_A_NEW}`), makeOrgCodeDoc(ORG_B, "Adv School A", OWNER_A, now));
  bWrongOrg.update(dbA.doc(`organisations/${ORG_A}`), { aliasCode: ALIAS_A_NEW, updatedAt: now });
  await assertFails(bWrongOrg.commit());

  // Wrong ownerUid (pointing at OWNER_B while OWNER_A executes)
  const bWrongOwner = dbA.batch();
  bWrongOwner.set(dbA.doc(`orgCodes/${ALIAS_A_NEW}`), makeOrgCodeDoc(ORG_A, "Adv School A", OWNER_B, now));
  bWrongOwner.update(dbA.doc(`organisations/${ORG_A}`), { aliasCode: ALIAS_A_NEW, updatedAt: now });
  await assertFails(bWrongOwner.commit());
});

test("Probe 9: DENY sending aliasCode during org create", async () => {
  const now = new Date();
  const uid = "adv_creator_9";
  const db = testEnv.authenticatedContext(uid).firestore();
  const b = db.batch();
  b.set(db.doc("orgCodes/p1234567"), makeOrgCodeDoc("org_adv_new9", "New School 9", uid, now));
  b.set(db.doc("organisations/org_adv_new9"), makeOrgDoc("p1234567", uid, "New School 9", now, { aliasCode: "q2345678" }));
  b.set(db.doc("organisations/org_adv_new9/members/" + uid), makeMemberDoc(uid, "OWNER", now, { settings: "edit" }));
  await assertFails(b.commit());
});

test("Probe 10: Ownership transfer — alias school without alias ownerUid DENY, with alias ALLOW, legacy non-alias ALLOW", async () => {
  const now = new Date();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();

  // Alias school WITHOUT orgCodes/{ALIAS_B}.ownerUid -> DENY
  const bBad = dbB.batch();
  bBad.update(dbB.doc(`organisations/${ORG_B}`), { ownerUid: NEW_OWNER_B, updatedAt: now });
  bBad.update(dbB.doc(`orgCodes/${CODE_B}`), { ownerUid: NEW_OWNER_B });
  bBad.update(dbB.doc(`organisations/${ORG_B}/members/${NEW_OWNER_B}`), { role: "OWNER", updatedAt: now });
  bBad.update(dbB.doc(`organisations/${ORG_B}/members/${OWNER_B}`), { role: "OTHER", updatedAt: now });
  await assertFails(bBad.commit());

  // Alias school WITH orgCodes/{ALIAS_B}.ownerUid -> ALLOW
  const bGoodB = dbB.batch();
  bGoodB.update(dbB.doc(`organisations/${ORG_B}`), { ownerUid: NEW_OWNER_B, updatedAt: now });
  bGoodB.update(dbB.doc(`orgCodes/${CODE_B}`), { ownerUid: NEW_OWNER_B });
  bGoodB.update(dbB.doc(`orgCodes/${ALIAS_B}`), { ownerUid: NEW_OWNER_B });
  bGoodB.update(dbB.doc(`organisations/${ORG_B}/members/${NEW_OWNER_B}`), { role: "OWNER", updatedAt: now });
  bGoodB.update(dbB.doc(`organisations/${ORG_B}/members/${OWNER_B}`), { role: "OTHER", updatedAt: now });
  await assertSucceeds(bGoodB.commit());

  // Legacy school WITHOUT aliasCode -> ALLOW as before
  const bGoodA = dbA.batch();
  bGoodA.update(dbA.doc(`organisations/${ORG_A}`), { ownerUid: NEW_OWNER_A, updatedAt: now });
  bGoodA.update(dbA.doc(`orgCodes/${CODE_A}`), { ownerUid: NEW_OWNER_A });
  bGoodA.update(dbA.doc(`organisations/${ORG_A}/members/${NEW_OWNER_A}`), { role: "OWNER", updatedAt: now });
  bGoodA.update(dbA.doc(`organisations/${ORG_A}/members/${OWNER_A}`), { role: "OTHER", updatedAt: now });
  await assertSucceeds(bGoodA.commit());
});

test("Probe 11: orgCodes/{alias} delete by non-owner DENY, owner ALLOW, list DENY", async () => {
  const dbOwnerB = testEnv.authenticatedContext(OWNER_B).firestore();
  const dbAdminA = testEnv.authenticatedContext(ADMIN_A).firestore();
  const dbTeacherA = testEnv.authenticatedContext(TEACHER_A).firestore();
  const dbOutsider = testEnv.authenticatedContext(OUTSIDER).firestore();

  await assertFails(dbOwnerB.collection("orgCodes").get());
  await assertFails(dbOutsider.collection("orgCodes").get());
  await assertFails(dbAdminA.doc(`orgCodes/${ALIAS_B}`).delete());
  await assertFails(dbTeacherA.doc(`orgCodes/${ALIAS_B}`).delete());
  await assertFails(dbOutsider.doc(`orgCodes/${ALIAS_B}`).delete());
  await assertSucceeds(dbOwnerB.doc(`orgCodes/${ALIAS_B}`).delete());
});

test("Probe 12: Legacy school without aliasCode preserves settings, sessionPromotion, and unauthorized DENY", async () => {
  const now = new Date();
  const dbSettings = testEnv.authenticatedContext(SETTINGS_STAFF_A).firestore();
  const dbPromo = testEnv.authenticatedContext(PROMO_STAFF_A).firestore();
  const dbTeacher = testEnv.authenticatedContext(TEACHER_A).firestore();

  await assertSucceeds(dbSettings.doc(`organisations/${ORG_A}`).update({ name: "Adv School A Renamed", updatedAt: now }));
  await assertSucceeds(dbPromo.doc(`organisations/${ORG_A}`).update({
    "settings.currentSession": "2027-28",
    "settings.sessionsCsv": "2026-27,2027-28",
    updatedAt: now,
  }));
  // sessionPromotion staff cannot alter passPercent or org name
  await assertFails(dbPromo.doc(`organisations/${ORG_A}`).update({ "settings.passPercent": 50, updatedAt: now }));
  await assertFails(dbPromo.doc(`organisations/${ORG_A}`).update({ name: "Hack", updatedAt: now }));
  // teacher cannot alter settings
  await assertFails(dbTeacher.doc(`organisations/${ORG_A}`).update({ name: "Hack", updatedAt: now }));
});

test("Probe 13: Parent/Transport lookup — primary and alias return same orgId (ALLOW), unauthenticated DENY", async () => {
  const dbParent = testEnv.authenticatedContext(PARENT_USER).firestore();
  const dbDriver = testEnv.authenticatedContext(DRIVER_USER).firestore();
  const dbAnon = testEnv.unauthenticatedContext().firestore();

  const pPrimary = await assertSucceeds(dbParent.doc(`orgCodes/${CODE_B}`).get());
  const pAlias = await assertSucceeds(dbParent.doc(`orgCodes/${ALIAS_B}`).get());
  const dPrimary = await assertSucceeds(dbDriver.doc(`orgCodes/${CODE_B}`).get());
  const dAlias = await assertSucceeds(dbDriver.doc(`orgCodes/${ALIAS_B}`).get());

  assert.equal(pPrimary.data().orgId, ORG_B);
  assert.equal(pAlias.data().orgId, ORG_B);
  assert.equal(dPrimary.data().orgId, ORG_B);
  assert.equal(dAlias.data().orgId, ORG_B);

  await assertFails(dbAnon.doc(`orgCodes/${CODE_B}`).get());
  await assertFails(dbAnon.doc(`orgCodes/${ALIAS_B}`).get());
});
