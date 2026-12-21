const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const FIXTURES_DIR = path.join(__dirname, "tests", "fixtures", "parent-link");

function loadFixture(fileName) {
  const filePath = path.join(FIXTURES_DIR, fileName);
  assert.equal(
    fs.existsSync(filePath),
    true,
    `Expected Kotlin-generated fixture at ${filePath}`
  );
  return JSON.parse(fs.readFileSync(filePath, "utf8"));
}

const FIXTURE_FILES = [
  "childSummary_active.json",
  "childSummary_left.json",
  "childSummary_rich_academic.json",
  "childSummary_fee_policy_1ga.json",
  "childSummary_truncated.json",
  "parentLinkCode_active.json",
];

const ORG_ID = "org_1";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";
const CHILD_KEY = "stu_10";
const LINK_CODE = "K7M2P9QX";

const OWNER_UID = "owner_1";
const ADMIN_UID = "admin_1";
const STAFF_STUDENTS_EDIT_UID = "staff_students_edit";
const STAFF_REGISTER_EDIT_UID = "staff_register_edit";
const STAFF_SETTINGS_EDIT_UID = "staff_settings_edit";
const STAFF_FEES_EDIT_UID = "staff_fees_edit";
const STAFF_ATTENDANCE_EDIT_UID = "staff_att_edit";
const STAFF_MARKS_EDIT_UID = "staff_marks_edit";
const STAFF_DIARY_EDIT_UID = "staff_diary_edit";
const STAFF_VIEW_ONLY_UID = "staff_view_only";
const STAFF_OTHER_SCHOOL_UID = "staff_other_school";
const OUTSIDER_UID = "outsider_user";
const PARENT_1_UID = "parent_uid_01";
const PARENT_2_UID = "parent_uid_02";
const PARENT_3_UID = "parent_uid_03";
const PARENT_4_UID = "parent_uid_04";
const PARENT_5_UID = "parent_uid_05";

let testEnv;

function makePermissions(overrides = {}) {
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
    ...overrides,
  };
}

function makeMember(uid, overrides = {}) {
  const ts = new Date(Date.now() - 10_000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.example`,
    mobile: "9000000000",
    role: "OFFICE_OPERATOR",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: makePermissions(),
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

async function seedOrgAndMembers() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 20_000);
    await db.doc(`organisations/${ORG_ID}`).set({
      orgCode: "sunrise-org",
      name: "Sunrise Education Trust",
      ownerUid: OWNER_UID,
      planTier: "PRO",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).set({
      schoolKey: SCHOOL_1,
      name: "Sunrise Public School",
      address: "Station Road",
      mobile: "9000000001",
      email: "sunrise@school.example",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_2}`).set({
      schoolKey: SCHOOL_2,
      name: "Sunrise Second Branch",
      address: "Civil Lines",
      mobile: "9000000002",
      email: "branch2@school.example",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });

    await db
      .doc(`organisations/${ORG_ID}/members/${OWNER_UID}`)
      .set(
        makeMember(OWNER_UID, {
          role: "OWNER",
          allSchools: true,
          schools: [SCHOOL_1, SCHOOL_2],
          permissions: makePermissions({
            students: "edit",
            studentRegister: "edit",
            settings: "edit",
            fees: "edit",
            attendance: "edit",
            marks: "edit",
            classDiary: "edit",
            members: "edit",
          }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${ADMIN_UID}`)
      .set(
        makeMember(ADMIN_UID, {
          role: "SCHOOL_ADMIN",
          schools: [SCHOOL_1],
          permissions: makePermissions({
            students: "edit",
            settings: "edit",
          }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_STUDENTS_EDIT_UID}`)
      .set(
        makeMember(STAFF_STUDENTS_EDIT_UID, {
          permissions: makePermissions({ students: "edit" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_REGISTER_EDIT_UID}`)
      .set(
        makeMember(STAFF_REGISTER_EDIT_UID, {
          permissions: makePermissions({ studentRegister: "edit" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_SETTINGS_EDIT_UID}`)
      .set(
        makeMember(STAFF_SETTINGS_EDIT_UID, {
          permissions: makePermissions({ settings: "edit" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_FEES_EDIT_UID}`)
      .set(
        makeMember(STAFF_FEES_EDIT_UID, {
          permissions: makePermissions({ fees: "edit", students: "none" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_ATTENDANCE_EDIT_UID}`)
      .set(
        makeMember(STAFF_ATTENDANCE_EDIT_UID, {
          role: "TEACHER",
          permissions: makePermissions({ attendance: "edit", students: "none" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_MARKS_EDIT_UID}`)
      .set(
        makeMember(STAFF_MARKS_EDIT_UID, {
          role: "TEACHER",
          permissions: makePermissions({ marks: "edit", students: "none" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_DIARY_EDIT_UID}`)
      .set(
        makeMember(STAFF_DIARY_EDIT_UID, {
          role: "TEACHER",
          permissions: makePermissions({ classDiary: "edit", students: "none" }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_VIEW_ONLY_UID}`)
      .set(
        makeMember(STAFF_VIEW_ONLY_UID, {
          role: "TEACHER",
          permissions: makePermissions({
            students: "view",
            studentRegister: "view",
            fees: "view",
            attendance: "view",
            marks: "view",
            classDiary: "view",
            settings: "view",
          }),
        })
      );

    await db
      .doc(`organisations/${ORG_ID}/members/${STAFF_OTHER_SCHOOL_UID}`)
      .set(
        makeMember(STAFF_OTHER_SCHOOL_UID, {
          schools: [SCHOOL_2],
          permissions: makePermissions({
            students: "edit",
            studentRegister: "edit",
            settings: "edit",
            fees: "edit",
          }),
        })
      );
  });
}

function childSummaryRef(db, childKey = CHILD_KEY) {
  return db.doc(`organisations/${ORG_ID}/childSummaries/${childKey}`);
}

function linkCodeRef(db, code = LINK_CODE) {
  return db.doc(`organisations/${ORG_ID}/parentLinkCodes/${code}`);
}

function linkCodesCollection(db) {
  return db.collection(`organisations/${ORG_ID}/parentLinkCodes`);
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await seedOrgAndMembers();
});

test("Contract 1: All 5 Kotlin-generated childSummary JSON fixtures pass real firestore.rules o9() and u1() validation on create and update", async () => {
  for (const fileName of FIXTURE_FILES) {
    assert.equal(
      fs.existsSync(path.join(FIXTURES_DIR, fileName)),
      true,
      `Missing fixture ${fileName}`
    );
  }

  const summaryFixtures = [
    "childSummary_active.json",
    "childSummary_left.json",
    "childSummary_rich_academic.json",
    "childSummary_fee_policy_1ga.json",
    "childSummary_truncated.json",
  ];

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  for (const fixtureName of summaryFixtures) {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await childSummaryRef(ctx.firestore()).delete();
    });

    const payload = loadFixture(fixtureName);
    // 1. Create from raw Kotlin-generated JSON fixture (regular create requires empty guardianUids under D6-1)
    await assertSucceeds(childSummaryRef(ownerDb).set({ ...payload, guardianUids: [] }));
    const snap = await assertSucceeds(childSummaryRef(ownerDb).get());
    assert.equal(snap.exists, true, `Document for ${fixtureName} must exist`);
    assert.equal(snap.data().childKey, CHILD_KEY);
    assert.equal(snap.data().orgId, ORG_ID);
    assert.equal(snap.data().schoolId, SCHOOL_1);

    // 2. Update preserving guardianUids with the same fixture shape (including non-empty seeded guardianUids)
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await childSummaryRef(ctx.firestore()).set(payload);
    });
    await assertSucceeds(
      childSummaryRef(ownerDb).set({
        ...payload,
        updatedAtMs: Date.now(),
      })
    );
  }
});

test("Contract 2: Staff role matrix for childSummaries create/update (n5 + o9 + u1) and guardianUids preservation", async () => {
  const activeSummary = loadFixture("childSummary_active.json");
  const richSummary = loadFixture("childSummary_rich_academic.json");
  const feePolicySummary = loadFixture("childSummary_fee_policy_1ga.json");

  // 1. Staff with students/studentRegister/settings/fees/attendance/marks/classDiary edit can create & update content
  const editors = [
    STAFF_STUDENTS_EDIT_UID,
    STAFF_REGISTER_EDIT_UID,
    STAFF_SETTINGS_EDIT_UID,
    STAFF_FEES_EDIT_UID,
    STAFF_ATTENDANCE_EDIT_UID,
    STAFF_MARKS_EDIT_UID,
    STAFF_DIARY_EDIT_UID,
  ];

  for (const uid of editors) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(childSummaryRef(db).set(activeSummary));
  }

  // 2. Seed summary with an existing linked guardian [PARENT_1_UID]
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set({
      ...activeSummary,
      guardianUids: [PARENT_1_UID],
    });
  });

  // 3. Fees / attendance / marks / diary / students editors CAN update content when guardianUids is preserved
  for (const uid of editors) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(
      childSummaryRef(db).set({
        ...feePolicySummary,
        guardianUids: [PARENT_1_UID],
      })
    );
  }

  // 4. Updating with richSummary while preserving guardianUids succeeds
  const feesDb = testEnv.authenticatedContext(STAFF_FEES_EDIT_UID).firestore();
  await assertSucceeds(
    childSummaryRef(feesDb).set({
      ...richSummary,
      guardianUids: [PARENT_1_UID],
    })
  );

  // 5. Non-Owner / non-Admin without settings edit CANNOT mutate guardianUids on childSummaries
  for (const uid of [
    STAFF_STUDENTS_EDIT_UID,
    STAFF_REGISTER_EDIT_UID,
    STAFF_FEES_EDIT_UID,
    STAFF_ATTENDANCE_EDIT_UID,
    STAFF_MARKS_EDIT_UID,
    STAFF_DIARY_EDIT_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(
      childSummaryRef(db).set({
        ...activeSummary,
        guardianUids: [],
      })
    );
  }

  // 6. View-only staff, other-school staff, and outsider are DENIED writes and unauthorized reads
  for (const uid of [
    STAFF_VIEW_ONLY_UID,
    STAFF_OTHER_SCHOOL_UID,
    OUTSIDER_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(
      childSummaryRef(db).set({
        ...activeSummary,
        guardianUids: [PARENT_1_UID],
      })
    );
  }

  // View-only staff on sch_1 can read childSummaries (activeSchoolMember), but other-school and outsider cannot
  const viewOnlyDb = testEnv
    .authenticatedContext(STAFF_VIEW_ONLY_UID)
    .firestore();
  await assertSucceeds(childSummaryRef(viewOnlyDb).get());

  const otherSchoolDb = testEnv
    .authenticatedContext(STAFF_OTHER_SCHOOL_UID)
    .firestore();
  await assertFails(childSummaryRef(otherSchoolDb).get());

  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(childSummaryRef(outsiderDb).get());
});

test("Contract 3: o9() rejects forbidden PII keys, invalid timestamps, invalid status/readOnlyUntilMs, and >4 guardians", async () => {
  const activeSummary = loadFixture("childSummary_active.json");
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // Forbidden PII key (fatherName / mobile / aadhaar)
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      fatherName: "Rajesh Sharma",
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      mobile: "9876543210",
    })
  );

  // updatedAtMs before 2020-01-01 (1577836800000)
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      updatedAtMs: 0,
    })
  );

  // ACTIVE status with non-zero readOnlyUntilMs
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      status: "ACTIVE",
      readOnlyUntilMs: 1798675200000,
    })
  );

  // LEFT status with readOnlyUntilMs == 0
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      status: "LEFT",
      readOnlyUntilMs: 0,
    })
  );

  // More than 4 guardianUids
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...activeSummary,
      guardianUids: [
        PARENT_1_UID,
        PARENT_2_UID,
        PARENT_3_UID,
        PARENT_4_UID,
        PARENT_5_UID,
      ],
    })
  );
});

test("Contract 4: parentLinkCodes create, scoped list, revoke ({revoked: true, usesLeft: 0}), and staff permission boundaries (n0 + z2)", async () => {
  const rawCodePayload = loadFixture("parentLinkCode_active.json");
  const nowMs = Date.now();

  // 0. Verify raw fixture createdBy ("owner_1") succeeds verbatim for OWNER_UID
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  await assertSucceeds(
    linkCodeRef(ownerDb).set({
      ...rawCodePayload,
      expiresAtMs: Math.max(rawCodePayload.expiresAtMs, nowMs + 7 * 86_400_000),
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await linkCodeRef(ctx.firestore()).delete();
  });

  // 1. Owner and staff with students / studentRegister / settings edit CAN create (with createdBy == auth.uid), list, and revoke codes
  for (const uid of [
    OWNER_UID,
    ADMIN_UID,
    STAFF_STUDENTS_EDIT_UID,
    STAFF_REGISTER_EDIT_UID,
    STAFF_SETTINGS_EDIT_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(
      linkCodeRef(db).set({
        ...rawCodePayload,
        createdBy: uid,
        createdAtMs: nowMs,
        expiresAtMs: nowMs + 7 * 86_400_000,
      })
    );

    // Scoped list query with childKey filter
    const snap = await assertSucceeds(
      linkCodesCollection(db)
        .where("childKey", "==", CHILD_KEY)
        .get()
    );
    assert.equal(snap.size, 1);

    // Revoke update matching ParentLinkRepository.revokeLinkCode: { revoked: true, usesLeft: 0 }
    await assertSucceeds(
      linkCodeRef(db).update({ revoked: true, usesLeft: 0 })
    );

    // Reset for next iteration
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await linkCodeRef(ctx.firestore()).delete();
    });
  }

  // 2. Staff who ONLY have fees / attendance / marks / classDiary edit (or view-only) CANNOT create, list, or revoke parentLinkCodes
  await assertSucceeds(
    linkCodeRef(ownerDb).set({
      ...rawCodePayload,
      createdBy: OWNER_UID,
      createdAtMs: nowMs,
      expiresAtMs: nowMs + 7 * 86_400_000,
    })
  );

  for (const uid of [
    STAFF_FEES_EDIT_UID,
    STAFF_ATTENDANCE_EDIT_UID,
    STAFF_MARKS_EDIT_UID,
    STAFF_DIARY_EDIT_UID,
    STAFF_VIEW_ONLY_UID,
    STAFF_OTHER_SCHOOL_UID,
    OUTSIDER_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(
      linkCodeRef(db, "K7M2P9QZ").set({
        ...rawCodePayload,
        code: "K7M2P9QZ",
        createdBy: uid,
        createdAtMs: nowMs,
        expiresAtMs: nowMs + 7 * 86_400_000,
      })
    );
    if (uid === STAFF_VIEW_ONLY_UID || uid === STAFF_OTHER_SCHOOL_UID) {
      // Has students view/edit at org level so d6 allows list, even though n0 denies create/revoke
      await assertSucceeds(
        linkCodesCollection(db)
          .where("childKey", "==", CHILD_KEY)
          .get()
      );
    } else {
      // Staff without students/studentRegister/settings view on the org (and outsiders) cannot list parentLinkCodes
      await assertFails(
        linkCodesCollection(db)
          .where("childKey", "==", CHILD_KEY)
          .get()
      );
    }
    await assertFails(
      linkCodeRef(db).update({ revoked: true, usesLeft: 0 })
    );
  }

  // 3. Non-Owner staff are denied direct delete on parentLinkCodes, whereas Owner is allowed (g3)
  const staffStudentsDb = testEnv
    .authenticatedContext(STAFF_STUDENTS_EDIT_UID)
    .firestore();
  await assertFails(linkCodeRef(staffStudentsDb).delete());
  await assertSucceeds(linkCodeRef(ownerDb).delete());
});

test("Contract 5: Parent single-doc get vs list on parentLinkCodes and atomic WriteBatch code redemption (s8 + F3)", async () => {
  const activeSummary = loadFixture("childSummary_active.json");
  const rawCodePayload = loadFixture("parentLinkCode_active.json");
  const nowMs = Date.now();
  const codePayload = {
    ...rawCodePayload,
    createdAtMs: Math.min(rawCodePayload.createdAtMs, nowMs - 60_000),
    expiresAtMs: Math.max(rawCodePayload.expiresAtMs, nowMs + 7 * 86_400_000),
  };

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  await assertSucceeds(childSummaryRef(ownerDb).set(activeSummary));
  await assertSucceeds(linkCodeRef(ownerDb).set(codePayload));

  const parent1Db = testEnv.authenticatedContext(PARENT_1_UID).firestore();

  // Parent CAN get a single code doc by exact 8-char code ID
  const codeSnap = await assertSucceeds(linkCodeRef(parent1Db).get());
  assert.equal(codeSnap.exists, true);

  // Parent CANNOT list parentLinkCodes (prevents code enumeration)
  await assertFails(linkCodesCollection(parent1Db).get());
  await assertFails(
    linkCodesCollection(parent1Db)
      .where("orgId", "==", ORG_ID)
      .where("schoolId", "==", SCHOOL_1)
      .get()
  );

  // Parent CANNOT read childSummary BEFORE redeeming the code
  await assertFails(childSummaryRef(parent1Db).get());

  // Parent atomic WriteBatch redemption: decrement usesLeft by 1 AND append own UID to guardianUids + set lastLinkCode
  const batch1 = parent1Db.batch();
  batch1.update(linkCodeRef(parent1Db), {
    usesLeft: codePayload.usesLeft - 1,
  });
  batch1.update(childSummaryRef(parent1Db), {
    guardianUids: [PARENT_1_UID],
    lastLinkCode: LINK_CODE,
    updatedAtMs: Date.now(),
  });
  await assertSucceeds(batch1.commit());

  // Now Parent 1 CAN read childSummary directly and via collectionGroup("childSummaries")
  const summarySnap = await assertSucceeds(childSummaryRef(parent1Db).get());
  assert.deepEqual(summarySnap.data().guardianUids, [PARENT_1_UID]);

  const cgSnap = await assertSucceeds(
    parent1Db
      .collectionGroup("childSummaries")
      .where("guardianUids", "array-contains", PARENT_1_UID)
      .get()
  );
  assert.equal(cgSnap.size, 1);
  assert.equal(cgSnap.docs[0].data().childKey, CHILD_KEY);

  // Parent 1 CANNOT redeem the same code again (already in guardianUids)
  const dupBatch = parent1Db.batch();
  dupBatch.update(linkCodeRef(parent1Db), {
    usesLeft: codePayload.usesLeft - 2,
  });
  dupBatch.update(childSummaryRef(parent1Db), {
    guardianUids: [PARENT_1_UID, PARENT_1_UID],
    lastLinkCode: LINK_CODE,
    updatedAtMs: Date.now(),
  });
  await assertFails(dupBatch.commit());

  // Parent 2 CAN redeem the second use of the same code (usesLeft: 1 -> 0)
  const parent2Db = testEnv.authenticatedContext(PARENT_2_UID).firestore();
  const batch2 = parent2Db.batch();
  batch2.update(linkCodeRef(parent2Db), {
    usesLeft: 0,
  });
  batch2.update(childSummaryRef(parent2Db), {
    guardianUids: [PARENT_1_UID, PARENT_2_UID],
    lastLinkCode: LINK_CODE,
    updatedAtMs: Date.now(),
  });
  await assertSucceeds(batch2.commit());

  // Parent 3 CANNOT redeem now that usesLeft == 0
  const parent3Db = testEnv.authenticatedContext(PARENT_3_UID).firestore();
  const batch3 = parent3Db.batch();
  batch3.update(linkCodeRef(parent3Db), {
    usesLeft: -1,
  });
  batch3.update(childSummaryRef(parent3Db), {
    guardianUids: [PARENT_1_UID, PARENT_2_UID, PARENT_3_UID],
    lastLinkCode: LINK_CODE,
    updatedAtMs: Date.now(),
  });
  await assertFails(batch3.commit());
});

test("Contract 6: Expired code, revoked code, and 5th guardian limit (max 4 guardians) are rejected by rules", async () => {
  const activeSummary = loadFixture("childSummary_active.json");
  const rawCodePayload = loadFixture("parentLinkCode_active.json");
  const nowMs = Date.now();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // 1. Creating an already-expired code is rejected by z2(); an existing code whose expiresAtMs has passed cannot be redeemed
  const expiredCode = "EXP23456";
  await assertSucceeds(childSummaryRef(ownerDb).set(activeSummary));
  await assertFails(
    linkCodeRef(ownerDb, expiredCode).set({
      ...rawCodePayload,
      code: expiredCode,
      createdAtMs: nowMs - 120_000,
      expiresAtMs: nowMs - 60_000,
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await linkCodeRef(ctx.firestore(), expiredCode).set({
      ...rawCodePayload,
      code: expiredCode,
      createdAtMs: nowMs - 120_000,
      expiresAtMs: nowMs - 60_000,
    });
  });

  const parent1Db = testEnv.authenticatedContext(PARENT_1_UID).firestore();
  const expiredBatch = parent1Db.batch();
  expiredBatch.update(linkCodeRef(parent1Db, expiredCode), { usesLeft: 1 });
  expiredBatch.update(childSummaryRef(parent1Db), {
    guardianUids: [PARENT_1_UID],
    lastLinkCode: expiredCode,
    updatedAtMs: nowMs,
  });
  await assertFails(expiredBatch.commit());

  // 2. A code created as active and then revoked ({ revoked: true, usesLeft: 0 }) cannot be redeemed
  const revokedCode = "REV23456";
  await assertSucceeds(
    linkCodeRef(ownerDb, revokedCode).set({
      ...rawCodePayload,
      code: revokedCode,
      createdAtMs: nowMs - 60_000,
      expiresAtMs: nowMs + 86_400_000,
      revoked: false,
    })
  );
  await assertSucceeds(
    linkCodeRef(ownerDb, revokedCode).update({
      revoked: true,
      usesLeft: 0,
    })
  );

  const revokedBatch = parent1Db.batch();
  revokedBatch.update(linkCodeRef(parent1Db, revokedCode), { usesLeft: 1 });
  revokedBatch.update(childSummaryRef(parent1Db), {
    guardianUids: [PARENT_1_UID],
    lastLinkCode: revokedCode,
    updatedAtMs: nowMs,
  });
  await assertFails(revokedBatch.commit());

  // 3. When 4 guardians are already linked, a 5th guardian cannot redeem even with a valid active code
  const validCode = "VAL23456";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set({
      ...activeSummary,
      guardianUids: [
        PARENT_1_UID,
        PARENT_2_UID,
        PARENT_3_UID,
        PARENT_4_UID,
      ],
    });
  });
  await assertSucceeds(
    linkCodeRef(ownerDb, validCode).set({
      ...rawCodePayload,
      code: validCode,
      createdAtMs: nowMs - 60_000,
      expiresAtMs: nowMs + 86_400_000,
      usesLeft: 2,
      revoked: false,
    })
  );

  const parent5Db = testEnv.authenticatedContext(PARENT_5_UID).firestore();
  const fifthBatch = parent5Db.batch();
  fifthBatch.update(linkCodeRef(parent5Db, validCode), { usesLeft: 1 });
  fifthBatch.update(childSummaryRef(parent5Db), {
    guardianUids: [
      PARENT_1_UID,
      PARENT_2_UID,
      PARENT_3_UID,
      PARENT_4_UID,
      PARENT_5_UID,
    ],
    lastLinkCode: validCode,
    updatedAtMs: nowMs,
  });
  await assertFails(fifthBatch.commit());
});

test("Contract 7: LEFT student read-only window enforcement (k0) and Parent self-unlink (s9) / Owner guardian removal (u1)", async () => {
  const leftSummary = loadFixture("childSummary_left.json");
  const nowMs = Date.now();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // 1. Linked parent CAN read LEFT childSummary while request.time.toMillis() <= readOnlyUntilMs
  await assertSucceeds(
    childSummaryRef(ownerDb).set({
      ...leftSummary,
      guardianUids: [],
      readOnlyUntilMs: Math.max(leftSummary.readOnlyUntilMs, nowMs + 86_400_000),
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set({
      ...leftSummary,
      guardianUids: [PARENT_1_UID, PARENT_2_UID],
      readOnlyUntilMs: Math.max(leftSummary.readOnlyUntilMs, nowMs + 86_400_000),
    });
  });

  const parent1Db = testEnv.authenticatedContext(PARENT_1_UID).firestore();
  const parent2Db = testEnv.authenticatedContext(PARENT_2_UID).firestore();
  await assertSucceeds(childSummaryRef(parent1Db).get());

  // 2. Parent 1 CANNOT remove Parent 2's UID, but CAN self-unlink (removing only PARENT_1_UID)
  await assertFails(
    childSummaryRef(parent1Db).update({
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
    })
  );
  await assertSucceeds(
    childSummaryRef(parent1Db).update({
      guardianUids: [PARENT_2_UID],
      updatedAtMs: nowMs,
    })
  );

  // After self-unlinking, Parent 1 can no longer read childSummary
  await assertFails(childSummaryRef(parent1Db).get());

  // 3. Owner/Admin CAN remove Parent 2's UID
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    childSummaryRef(adminDb).update({
      guardianUids: [],
      updatedAtMs: nowMs,
    })
  );

  // 4. Once readOnlyUntilMs is in the past, even a linked parent is DENIED read access
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set({
      ...leftSummary,
      guardianUids: [PARENT_2_UID],
      readOnlyUntilMs: nowMs - 60_000,
    });
  });
  await assertFails(childSummaryRef(parent2Db).get());
});

test("Contract 8 (M8): v1-rich.json additive fields accepted, unknown/forbidden fields & cap breaches rejected, old-shape docs readable, and Parent writes strictly restricted", async () => {
  const richM8 = loadFixture("v1-rich.json");
  const legacyOldShape = loadFixture("childSummary_active.json");
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const parent1Db = testEnv.authenticatedContext(PARENT_1_UID).firestore();
  const nowMs = Date.now();

  // 1. v1-rich.json with ALL M8 optional fields (publishedAtMs, 31 recentDays, 10 lastReceipts,
  //    installments, policyNote, 5 results with subjects, pinned notices, diary kind+dueDate) succeeds
  await assertSucceeds(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
    });
  });
  const richSnap = await assertSucceeds(childSummaryRef(parent1Db).get());
  assert.equal(richSnap.exists, true);
  assert.equal(richSnap.data().schemaVersion, 1);
  assert.equal(richSnap.data().attendance.recentDays.length, 31);
  assert.equal(richSnap.data().fees.lastReceipts.length, 10);
  assert.equal(richSnap.data().fees.installments.length, 4);
  assert.equal(richSnap.data().results.length, 5);
  assert.equal(richSnap.data().notices[0].pinned, true);
  assert.equal(richSnap.data().diary[0].kind, "HOMEWORK");

  // 2. Unknown / forbidden fields rejected at top-level, attendance, and fees
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      unknownTopKey: "nope",
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      attendance: { ...richM8.attendance, privateMedicalReason: "forbidden" },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      fees: { ...richM8.fees, fatherMobile: "9876543210" },
    })
  );

  // 3. M8 cap breaches rejected by o9()
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      attendance: {
        ...richM8.attendance,
        recentDays: [...richM8.attendance.recentDays, { date: "2026-11-09", status: "P" }], // 32 > 31
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      fees: {
        ...richM8.fees,
        lastReceipts: [
          ...richM8.fees.lastReceipts,
          { receiptNo: "RCP-11", date: "2026-04-01", amount: 500, mode: "CASH" }, // 11 > 10
        ],
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      fees: {
        ...richM8.fees,
        installments: Array.from({ length: 13 }, (_, idx) => ({
          dueDate: `2026-01-${String(idx + 1).padStart(2, "0")}`,
          amountPaise: 10000,
          paid: false,
        })), // 13 > 12
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      fees: {
        ...richM8.fees,
        policyNote: "A".repeat(121), // 121 > 120
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
      results: [...richM8.results, richM8.results[0]], // 6 > 5
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: 1000, // < 2020-01-01
    })
  );

  // 4. Parent is STILL denied all arbitrary writes to childSummaries (e.g. modifying fees, notices, publishedAtMs, deleting)
  await assertFails(
    childSummaryRef(parent1Db).update({
      publishedAtMs: nowMs + 1000,
    })
  );
  await assertFails(
    childSummaryRef(parent1Db).update({
      fees: { ...richM8.fees, totalDue: 0 },
    })
  );
  await assertFails(childSummaryRef(parent1Db).delete());
  await assertFails(
    childSummaryRef(parent1Db, "stu_brand_new").set({
      ...richM8,
      childKey: "stu_brand_new",
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
    })
  );

  // 5. Legacy pre-M8 old-shape doc (without publishedAtMs, installments, policyNote, subjects, pinned, kind/dueDate)
  //    remains writable by staff and readable by linked guardian
  await assertSucceeds(
    childSummaryRef(ownerDb).set({
      ...legacyOldShape,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs,
    })
  );
  const oldSnap = await assertSucceeds(childSummaryRef(parent1Db).get());
  assert.equal(oldSnap.exists, true);
  assert.equal(oldSnap.data().publishedAtMs, undefined);
  assert.equal(oldSnap.data().fees.policyNote, undefined);
});

test("Contract 9 (M9): v1-rich-m9.json curriculum + library additive fields accepted, caps/keys/ranges enforced, Librarian & Academic Manager allowed, and old-shape docs stay valid", async () => {
  const richM9 = loadFixture("v1-rich-m9.json");
  const richM8 = loadFixture("v1-rich.json");
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const parent1Db = testEnv.authenticatedContext(PARENT_1_UID).firestore();
  const nowMs = Date.now();

  const LIBRARIAN_UID = "staff_librarian_m9";
  const ACADEMIC_MGR_UID = "staff_acad_mgr_m9";
  const TEACHER_STOCK_ONLY_UID = "teacher_stock_only_m9";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}/members/${LIBRARIAN_UID}`).set(
      makeMember(LIBRARIAN_UID, {
        role: "OTHER",
        permissions: makePermissions({ stock: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${ACADEMIC_MGR_UID}`).set(
      makeMember(ACADEMIC_MGR_UID, {
        role: "OFFICE_OPERATOR",
        permissions: makePermissions({ teachers: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${TEACHER_STOCK_ONLY_UID}`).set(
      makeMember(TEACHER_STOCK_ONLY_UID, {
        role: "TEACHER",
        permissions: makePermissions({ stock: "edit" }),
      })
    );
  });

  const m9Payload = {
    ...richM9,
    guardianUids: [PARENT_1_UID],
    updatedAtMs: nowMs,
    publishedAtMs: nowMs,
  };

  // 1. v1-rich-m9.json create succeeds for OWNER (empty guardianUids) and is readable by linked guardian once seeded
  await assertSucceeds(childSummaryRef(ownerDb).set({ ...m9Payload, guardianUids: [] }));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await childSummaryRef(ctx.firestore()).set(m9Payload);
  });
  const snap = await assertSucceeds(childSummaryRef(parent1Db).get());
  assert.equal(snap.exists, true);
  assert.equal(snap.data().schemaVersion, 1);
  assert.equal(snap.data().curriculum.length, 3);
  assert.equal(snap.data().library.openLoans.length, 2);
  assert.equal(snap.data().library.openCount, 2);
  assert.equal(snap.data().library.overdueCount, richM9.library.overdueCount);
  assert.equal(snap.data().library.pendingFinePaise, richM9.library.pendingFinePaise);

  // 2. Librarian (non-Teacher stock:edit) and Academic Manager (non-Teacher teachers:edit) CAN update/create M9 summary
  const librarianDb = testEnv.authenticatedContext(LIBRARIAN_UID).firestore();
  const acadMgrDb = testEnv.authenticatedContext(ACADEMIC_MGR_UID).firestore();
  const teacherStockDb = testEnv.authenticatedContext(TEACHER_STOCK_ONLY_UID).firestore();

  await assertSucceeds(
    childSummaryRef(librarianDb).set({
      ...m9Payload,
      updatedAtMs: nowMs + 1000,
      publishedAtMs: nowMs + 1000,
      summaryHash: "11112222333344445555666677778888",
    })
  );
  await assertSucceeds(
    childSummaryRef(acadMgrDb, "stu_m9_acad").set({
      ...m9Payload,
      childKey: "stu_m9_acad",
      guardianUids: [],
      updatedAtMs: nowMs + 2000,
      publishedAtMs: nowMs + 2000,
    })
  );
  // TEACHER with ONLY stock:edit (no marks/attendance/diary/students) is STILL denied
  await assertFails(
    childSummaryRef(teacherStockDb, "stu_m9_teacher_denied").set({
      ...m9Payload,
      childKey: "stu_m9_teacher_denied",
    })
  );

  // 3. Unknown / forbidden nested fields rejected
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      curriculum: [{ ...m9Payload.curriculum[0], teacherNote: "Private note" }],
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      library: { ...m9Payload.library, borrowerName: "Aarav Sharma" },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      library: {
        ...m9Payload.library,
        openLoans: [{ ...m9Payload.library.openLoans[0], accessionNumber: "ACC-1001" }],
      },
    })
  );

  // 4. M9 cap & range breaches rejected
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      curriculum: Array.from({ length: 13 }, (_, i) => ({
        subject: `Subject ${i + 1}`,
        completedChapters: 1,
        totalChapters: 2,
        percentDone: 50,
      })), // 13 > 12
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      curriculum: [{ ...m9Payload.curriculum[0], percentDone: 101 }],
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      library: {
        ...m9Payload.library,
        openLoans: Array.from({ length: 6 }, (_, i) => ({
          title: `Book ${i + 1}`,
          dueDate: "2026-12-20",
          overdue: false,
        })), // 6 > 5
        openCount: 6,
        overdueCount: 0,
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      library: {
        ...m9Payload.library,
        openCount: 1,
        overdueCount: 2, // overdueCount > openCount
      },
    })
  );
  await assertFails(
    childSummaryRef(ownerDb).set({
      ...m9Payload,
      library: {
        ...m9Payload.library,
        pendingFinePaise: -50,
      },
    })
  );

  // 5. Parent cannot modify curriculum or library fields
  await assertFails(
    childSummaryRef(parent1Db).update({
      curriculum: [],
    })
  );
  await assertFails(
    childSummaryRef(parent1Db).update({
      library: { openLoans: [], openCount: 0, overdueCount: 0 },
    })
  );

  // 6. Pre-M9 doc without curriculum/library remains writable and readable
  await assertSucceeds(
    childSummaryRef(ownerDb).set({
      ...richM8,
      guardianUids: [PARENT_1_UID],
      updatedAtMs: nowMs + 3000,
      publishedAtMs: nowMs + 3000,
    })
  );
  const preM9Snap = await assertSucceeds(childSummaryRef(parent1Db).get());
  assert.equal(preM9Snap.data().curriculum, undefined);
  assert.equal(preM9Snap.data().library, undefined);
});


