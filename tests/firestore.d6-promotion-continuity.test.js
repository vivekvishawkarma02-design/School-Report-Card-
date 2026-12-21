/**
 * TASK D6-1 — Firestore Rules Emulator Tests for Session Promotion Continuity (Option D, Phase 1).
 *
 * Covers:
 *  - Tightened `x8` regular create (`guardianUids.size() == 0` required outside promotion)
 *  - `P0` carry-forward guard (allow + deny cases)
 *  - `P1` detach & undo guard (allow + deny cases)
 *  - `studentRootId` immutability on `childSummaries` and `students`
 *
 * Run via:
 *   firebase emulators:exec --only firestore --project demo-no-project \
 *     'node --test tests/firestore.d6-promotion-continuity.test.js'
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

const ORG_ID = "org_d6";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";

const PROMOTER_UID = "staff_promoter";
const NO_PERM_STAFF_UID = "staff_no_promo";
const PARENT_1 = "parent_uid_1";
const PARENT_2 = "parent_uid_2";
const PARENT_3 = "parent_uid_3";
const PARENT_4 = "parent_uid_4";
const PARENT_5 = "parent_uid_5";
const PARENT_EXTRA = "parent_uid_attacker";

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

function makeSummary(childKey, overrides = {}) {
  const now = Date.now() - 5000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Demo Public School",
    childKey,
    childName: "Aarav Sharma",
    className: "5",
    section: "A",
    rollNo: 1,
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: [],
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    attendance: { monthIso: "2026-12", present: 0, absent: 0, leave: 0, recentDays: [] },
    fees: { totalDue: 0, nextDueDate: "", lastReceipts: [], pendingMonths: [] },
    results: [],
    notices: [],
    diary: [],
    ...overrides,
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
    await db.doc(`organisations/${ORG_ID}`).set({
      orgCode: "d6-org",
      name: "D6 Test Org",
      ownerUid: "owner_d6",
      planTier: "PRO",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/members/${PROMOTER_UID}`).set({
      uid: PROMOTER_UID,
      name: "Promoter Staff",
      role: "OFFICE_OPERATOR",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: makePerms({ sessionPromotion: "edit", students: "edit" }),
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/members/${NO_PERM_STAFF_UID}`).set({
      uid: NO_PERM_STAFF_UID,
      name: "No Promo Staff",
      role: "OFFICE_OPERATOR",
      status: "active",
      allSchools: false,
      schools: [SCHOOL_1],
      permissions: makePerms({ students: "edit" }),
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).set(
      makeSummary("stu_old_s1", {
        studentRootId: "sroot_stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
      })
    );
    await db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s2`).set(
      makeSummary("stu_old_s2", {
        schoolId: SCHOOL_2,
        studentRootId: "sroot_stu_old_s2",
        guardianUids: [PARENT_1],
      })
    );
    await db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_4`).set(
      makeSummary("stu_old_4", {
        studentRootId: "sroot_stu_old_4",
        guardianUids: [PARENT_1, PARENT_2, PARENT_3, PARENT_4],
      })
    );
  });
});

test("x8 regular create allows empty guardianUids", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertSucceeds(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_reg_empty`).set(
      makeSummary("stu_reg_empty", { guardianUids: [] })
    )
  );
});

test("x8 regular create DENIES non-empty guardianUids without promotedFromChildKey", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_reg_nonempty`).set(
      makeSummary("stu_reg_nonempty", { guardianUids: [PARENT_1] })
    )
  );
});

test("P0 DENIES carry from different school", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_cross`).set(
      makeSummary("stu_new_cross", {
        schoolId: SCHOOL_1,
        studentRootId: "sroot_stu_old_s2",
        promotedFromChildKey: "stu_old_s2",
        guardianUids: [PARENT_1],
      })
    )
  );
});

test("P0 DENIES carry when new guardianUids is NOT a subset of old", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_inject`).set(
      makeSummary("stu_new_inject", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_EXTRA],
      })
    )
  );
});

test("P0 DENIES carry with more than 4 guardianUids", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_5`).set(
      makeSummary("stu_new_5", {
        studentRootId: "sroot_stu_old_4",
        promotedFromChildKey: "stu_old_4",
        guardianUids: [PARENT_1, PARENT_2, PARENT_3, PARENT_4, PARENT_5],
      })
    )
  );
});

test("P0 DENIES carry by staff without sessionPromotion permission", async () => {
  const db = testEnv.authenticatedContext(NO_PERM_STAFF_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_noperm`).set(
      makeSummary("stu_new_noperm", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
      })
    )
  );
});

test("P0 ALLOWS valid carry and P1 ALLOWS detach after new doc exists", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const now = Date.now() - 2000;
  await assertSucceeds(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_ok`).set(
      makeSummary("stu_new_ok", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
        updatedAtMs: now,
      })
    )
  );
  await assertSucceeds(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_new_ok",
      updatedAtMs: now + 100,
    })
  );
});

test("P1 DENIES detach when new doc does not exist", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_does_not_exist",
      updatedAtMs: Date.now() - 1000,
    })
  );
});

test("P1 ALLOWS undo restore of old doc when new doc still holds exact UIDs", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const now = Date.now() - 1000;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adb = ctx.firestore();
    await adb.doc(`organisations/${ORG_ID}/childSummaries/stu_new_undo`).set(
      makeSummary("stu_new_undo", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
      })
    );
    await adb.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_new_undo",
    });
  });

  await assertSucceeds(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [PARENT_1, PARENT_2],
      promotedToChildKey: "",
      updatedAtMs: now,
    })
  );
  await assertSucceeds(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_new_undo`).update({
      guardianUids: [],
      updatedAtMs: now + 100,
    })
  );
});

test("P0 DENIES closed D6-1b schema weaknesses on promotion carry", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const baseCarry = {
    studentRootId: "sroot_stu_old_s1",
    promotedFromChildKey: "stu_old_s1",
    guardianUids: [PARENT_1, PARENT_2],
  };
  const badCases = [
    ["childName_int", { childName: 12345 }],
    ["schoolDisplayName_500", { schoolDisplayName: "S".repeat(500) }],
    ["fees_unknown_key", { fees: { totalDue: 0, nextDueDate: "", lastReceipts: [], pendingMonths: [], phone: "9876543210" } }],
    ["fees_over_receipts", { fees: { totalDue: 0, nextDueDate: "", lastReceipts: Array.from({ length: 11 }, (_, i) => ({ receiptNo: `R${i}` })), pendingMonths: [] } }],
    ["results_20", { results: Array.from({ length: 20 }, (_, i) => ({ examTitle: `E${i}` })) }],
    ["notices_25", { notices: Array.from({ length: 25 }, (_, i) => ({ id: `n${i}`, title: `T${i}` })) }],
    ["diary_80", { diary: Array.from({ length: 80 }, (_, i) => ({ id: `d${i}`, subject: "M", shortText: "H" })) }],
    ["status_bogus", { status: "BOGUS_STATUS" }],
    ["readOnlyUntilMs_neg", { readOnlyUntilMs: -1 }],
  ];
  for (const [label, override] of badCases) {
    await assertFails(
      db.doc(`organisations/${ORG_ID}/childSummaries/stu_bad_${label}`).set(
        makeSummary(`stu_bad_${label}`, { ...baseCarry, ...override })
      ),
      `P0 must reject ${label}`
    );
  }
});

test("P0 DENIES duplicate guardianUids and self-promotion", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_dup_uid`).set(
      makeSummary("stu_dup_uid", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_1],
      })
    )
  );
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).set(
      makeSummary("stu_old_s1", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1],
      })
    )
  );
});

test("P0/P1 DENY guardian and staff without sessionPromotion permission from carry or detach", async () => {
  const guardianDb = testEnv.authenticatedContext(PARENT_1).firestore();
  const noPermDb = testEnv.authenticatedContext(NO_PERM_STAFF_UID).firestore();
  const now = Date.now() - 1000;

  // Guardian cannot carry
  await assertFails(
    guardianDb.doc(`organisations/${ORG_ID}/childSummaries/stu_gd_carry`).set(
      makeSummary("stu_gd_carry", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1],
      })
    )
  );

  // Seed valid new doc for detach checks
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/childSummaries/stu_new_perm`).set(
      makeSummary("stu_new_perm", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
      })
    );
  });

  // Guardian cannot detach
  await assertFails(
    guardianDb.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_new_perm",
      updatedAtMs: now,
    })
  );

  // Staff without sessionPromotion:edit cannot detach
  await assertFails(
    noPermDb.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_new_perm",
      updatedAtMs: now,
    })
  );
});

test("P0+P1 ALLOW atomic writeBatch carry+detach in BOTH orders", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const now = Date.now() - 1000;

  // Order 1: carry new doc first, then detach old doc
  const b1 = db.batch();
  b1.set(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_batch_1`),
    makeSummary("stu_batch_1", {
      studentRootId: "sroot_stu_old_s1",
      promotedFromChildKey: "stu_old_s1",
      guardianUids: [PARENT_1, PARENT_2],
      updatedAtMs: now,
    })
  );
  b1.update(db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`), {
    guardianUids: [],
    promotedToChildKey: "stu_batch_1",
    updatedAtMs: now,
  });
  await assertSucceeds(b1.commit());

  // Order 2: detach old doc first, then carry new doc (on stu_old_4)
  const b2 = db.batch();
  b2.update(db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_4`), {
    guardianUids: [],
    promotedToChildKey: "stu_batch_2",
    updatedAtMs: now,
  });
  b2.set(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_batch_2`),
    makeSummary("stu_batch_2", {
      studentRootId: "sroot_stu_old_4",
      promotedFromChildKey: "stu_old_4",
      guardianUids: [PARENT_1, PARENT_2, PARENT_3, PARENT_4],
      updatedAtMs: now,
    })
  );
  await assertSucceeds(b2.commit());
});

test("P1 DENIES repopulating old doc guardianUids after detach without undo", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const now = Date.now() - 1000;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adb = ctx.firestore();
    await adb.doc(`organisations/${ORG_ID}/childSummaries/stu_new_gone`).set(
      makeSummary("stu_new_gone", {
        studentRootId: "sroot_stu_old_s1",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [], // already cleared
      })
    );
    await adb.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [],
      promotedToChildKey: "stu_new_gone",
    });
  });

  // Keeping promotedToChildKey set while repopulating guardianUids -> DENY
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [PARENT_1, PARENT_2],
      updatedAtMs: now,
    })
  );

  // Clearing promotedToChildKey while new doc no longer holds exact UIDs -> DENY
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      guardianUids: [PARENT_1, PARENT_2],
      promotedToChildKey: "",
      updatedAtMs: now,
    })
  );
});

test("studentRootId is immutable on childSummaries once set and on P0 carry mismatch", async () => {
  const db = testEnv.authenticatedContext(PROMOTER_UID).firestore();
  const now = Date.now() - 1000;

  // Carry with mismatched studentRootId -> DENY
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_bad_root`).set(
      makeSummary("stu_bad_root", {
        studentRootId: "sroot_wrong",
        promotedFromChildKey: "stu_old_s1",
        guardianUids: [PARENT_1, PARENT_2],
      })
    )
  );

  // Update trying to mutate studentRootId on existing doc -> DENY
  await assertFails(
    db.doc(`organisations/${ORG_ID}/childSummaries/stu_old_s1`).update({
      studentRootId: "sroot_mutated",
      updatedAtMs: now,
    })
  );
});

