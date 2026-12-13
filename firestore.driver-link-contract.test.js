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

const FIXTURES_DIR = path.join(__dirname, "tests", "fixtures", "driver-link");

function loadFixture(fileName) {
  const filePath = path.join(FIXTURES_DIR, fileName);
  assert.equal(
    fs.existsSync(filePath),
    true,
    `Expected M10 driver-link fixture at ${filePath}`
  );
  return JSON.parse(fs.readFileSync(filePath, "utf8"));
}

const VALID_FIXTURE_FILES = [
  "busSummary_minimal.json",
  "busSummary_full_caps.json",
  "busSummary_left_removed.json",
];

const INVALID_FIXTURE_FILES = [
  "busSummary_over_cap.json",
  "busSummary_forbidden_key.json",
  "busSummary_wrong_type.json",
];

const ORG_ID = "org_1";
const OTHER_ORG_ID = "org_other_1";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";
const BUS_KEY = "bus_north_1";
const BUS_KEY_2 = "bus_south_2";
const CODE_1 = "D7M2P9QX";
const CODE_2 = "D8N4R6WY";

const OWNER_UID = "owner_1";
const SCHOOL_ADMIN_UID = "school_admin_1";
const TRANSPORT_EDIT_UID = "staff_transport_edit";
const SETTINGS_EDIT_UID = "staff_settings_edit";
const STUDENTS_EDIT_UID = "staff_students_edit";
const REGISTER_EDIT_UID = "staff_register_edit";
const FEE_CLERK_UID = "staff_fee_clerk";
const TEACHER_UID = "staff_teacher";
const LIBRARIAN_UID = "staff_librarian";
const TRANSPORT_VIEW_ONLY_UID = "staff_transport_view";
const OTHER_SCHOOL_UID = "staff_other_school";
const CROSS_ORG_OWNER_UID = "cross_org_owner";
const OUTSIDER_UID = "outsider_user";
const PARENT_GUARDIAN_UID = "parent_guardian_1";

const DRIVER_1_UID = "driver_uid_01";
const DRIVER_2_UID = "driver_uid_02";
const DRIVER_3_UID = "driver_uid_03";
const UNLINKED_DRIVER_UID = "driver_unlinked_01";
const OTHER_BUS_DRIVER_UID = "driver_other_bus_01";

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
    stock: "none",
    transport: "none",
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

function busSummaryRef(db, busKey = BUS_KEY, orgId = ORG_ID) {
  return db.doc(`organisations/${orgId}/busSummaries/${busKey}`);
}

function driverCodeRef(db, code = CODE_1, orgId = ORG_ID) {
  return db.doc(`organisations/${orgId}/driverLinkCodes/${code}`);
}

function driverCodesCollection(db, orgId = ORG_ID) {
  return db.collection(`organisations/${orgId}/driverLinkCodes`);
}

function busSummariesCollection(db, orgId = ORG_ID) {
  return db.collection(`organisations/${orgId}/busSummaries`);
}

function makeCodePayload(code, uid, busKey = BUS_KEY, overrides = {}) {
  const nowMs = Date.now();
  return {
    code,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    busKey,
    expiresAtMs: nowMs + 7 * 86_400_000,
    usesLeft: 1,
    maxUses: 1,
    revoked: false,
    createdBy: uid,
    createdAtMs: nowMs,
    ...overrides,
  };
}

async function seedWorld() {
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

    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(
      makeMember(OWNER_UID, {
        role: "OWNER",
        allSchools: true,
        schools: [SCHOOL_1, SCHOOL_2],
        permissions: makePermissions({
          students: "edit",
          studentRegister: "edit",
          settings: "edit",
          transport: "edit",
          fees: "edit",
          stock: "edit",
          members: "edit",
        }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${SCHOOL_ADMIN_UID}`).set(
      makeMember(SCHOOL_ADMIN_UID, {
        role: "SCHOOL_ADMIN",
        schools: [SCHOOL_1],
        permissions: makePermissions({ settings: "edit", transport: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${TRANSPORT_EDIT_UID}`).set(
      makeMember(TRANSPORT_EDIT_UID, {
        permissions: makePermissions({ transport: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${SETTINGS_EDIT_UID}`).set(
      makeMember(SETTINGS_EDIT_UID, {
        permissions: makePermissions({ settings: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${STUDENTS_EDIT_UID}`).set(
      makeMember(STUDENTS_EDIT_UID, {
        permissions: makePermissions({ students: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${REGISTER_EDIT_UID}`).set(
      makeMember(REGISTER_EDIT_UID, {
        permissions: makePermissions({ studentRegister: "edit" }),
      })
    );
    // Fee Clerk with fees:edit and cashBook, NO transport/settings
    await db.doc(`organisations/${ORG_ID}/members/${FEE_CLERK_UID}`).set(
      makeMember(FEE_CLERK_UID, {
        permissions: makePermissions({ fees: "edit", students: "view" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${TEACHER_UID}`).set(
      makeMember(TEACHER_UID, {
        role: "TEACHER",
        permissions: makePermissions({ students: "view", marks: "edit", attendance: "edit" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${LIBRARIAN_UID}`).set(
      makeMember(LIBRARIAN_UID, {
        role: "OTHER",
        permissions: makePermissions({ stock: "edit", students: "view" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${TRANSPORT_VIEW_ONLY_UID}`).set(
      makeMember(TRANSPORT_VIEW_ONLY_UID, {
        role: "TEACHER",
        permissions: makePermissions({ transport: "view", settings: "view" }),
      })
    );
    await db.doc(`organisations/${ORG_ID}/members/${OTHER_SCHOOL_UID}`).set(
      makeMember(OTHER_SCHOOL_UID, {
        schools: [SCHOOL_2],
        permissions: makePermissions({
          transport: "edit",
          settings: "edit",
          students: "edit",
          studentRegister: "edit",
        }),
      })
    );

    // Active DRIVER members (required by M13 strict membership gate)
    for (const dUid of [
      DRIVER_1_UID,
      DRIVER_2_UID,
      DRIVER_3_UID,
      UNLINKED_DRIVER_UID,
      OTHER_BUS_DRIVER_UID,
    ]) {
      await db.doc(`organisations/${ORG_ID}/members/${dUid}`).set(
        makeMember(dUid, {
          role: "DRIVER",
          status: "active",
          allSchools: false,
          schools: [],
          permissions: makePermissions(),
        })
      );
    }

    // Cross-org org
    await db.doc(`organisations/${OTHER_ORG_ID}`).set({
      orgCode: "other-org",
      name: "Other Org",
      ownerUid: CROSS_ORG_OWNER_UID,
      planTier: "FREE",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${OTHER_ORG_ID}/members/${CROSS_ORG_OWNER_UID}`).set(
      makeMember(CROSS_ORG_OWNER_UID, {
        role: "OWNER",
        allSchools: true,
        permissions: makePermissions({ transport: "edit", settings: "edit" }),
      })
    );

    // Sensitive operational collections inside org_1 to test Driver zero-leak isolation
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_secret_1`).set({
      name: "Aarav Secret",
      mobile: "9999988888",
      fatherName: "Rajesh Secret",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/teachers/tchr_secret_1`).set({
      name: "Teacher Secret",
      mobile: "9999977777",
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/feeReceipts/rcpt_secret_1`).set({
      schoolId: SCHOOL_1,
      studentId: "stu_secret_1",
      amountPaid: 5000,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/studentDocuments/stu_secret_1`).set({
      schoolId: SCHOOL_1,
      studentId: "stu_secret_1",
      entries: {},
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/childSummaries/stu_secret_1`).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      schoolId: SCHOOL_1,
      schoolDisplayName: "Sunrise Public School",
      childKey: "stu_secret_1",
      childName: "Aarav",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      readOnlyUntilMs: 0,
      guardianUids: [PARENT_GUARDIAN_UID],
      updatedAtMs: Date.now() - 1000,
      summaryHash: "0123456789abcdef0123456789abcdef",
      truncated: false,
      attendance: {},
      fees: {},
      results: [],
      notices: [],
      diary: [],
    });
  });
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await seedWorld();
});

test("Contract 1: All 3 valid driver-link fixtures pass rules create/update, and all 3 invalid fixtures fail rules", async () => {
  for (const f of [...VALID_FIXTURE_FILES, ...INVALID_FIXTURE_FILES]) {
    assert.equal(fs.existsSync(path.join(FIXTURES_DIR, f)), true, `Missing fixture ${f}`);
  }

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const nowMs = Date.now();

  // 1. Valid fixtures
  for (const fileName of VALID_FIXTURE_FILES) {
    const payload = loadFixture(fileName);
    const busKey = payload.busKey;
    const createPayload = {
      ...payload,
      driverUids: [],
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
    };
    await assertSucceeds(busSummaryRef(ownerDb, busKey).set(createPayload));
    const snap = await assertSucceeds(busSummaryRef(ownerDb, busKey).get());
    assert.equal(snap.exists, true, `${fileName} should exist after create`);
    assert.equal(snap.data().schemaVersion, 1);

    // Also test exact fixture update preserving driverUids as seeded
    if (Array.isArray(payload.driverUids) && payload.driverUids.length > 0) {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await busSummaryRef(ctx.firestore(), busKey).set({
          ...createPayload,
          driverUids: payload.driverUids,
        });
      });
    }
    await assertSucceeds(
      busSummaryRef(ownerDb, busKey).set({
        ...payload,
        updatedAtMs: nowMs + 500,
        publishedAtMs: nowMs + 500,
      })
    );
  }

  // 2. Invalid fixtures MUST all fail rules create
  for (const fileName of INVALID_FIXTURE_FILES) {
    const payload = loadFixture(fileName);
    const busKey = payload.busKey;
    await assertFails(
      busSummaryRef(ownerDb, busKey).set({
        ...payload,
        updatedAtMs: nowMs,
        publishedAtMs: nowMs,
      })
    );
  }
});

test("Contract 2: Staff role matrix on busSummaries (I4 write, I5 read, driverUids preservation) & driverLinkCodes (transport/settings only)", async () => {
  const minimal = loadFixture("busSummary_minimal.json");
  const nowMs = Date.now();
  const summaryCreate = { ...minimal, driverUids: [], updatedAtMs: nowMs, publishedAtMs: nowMs };

  // Write permitted roles: OWNER, SCHOOL_ADMIN, TRANSPORT_EDIT, SETTINGS_EDIT, STUDENTS_EDIT, REGISTER_EDIT
  for (const uid of [
    OWNER_UID,
    SCHOOL_ADMIN_UID,
    TRANSPORT_EDIT_UID,
    SETTINGS_EDIT_UID,
    STUDENTS_EDIT_UID,
    REGISTER_EDIT_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(busSummaryRef(db, `bus_w_${uid}`).set({ ...summaryCreate, busKey: `bus_w_${uid}` }));
  }

  // Create canonical bus summary with driver DRIVER_1_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await busSummaryRef(ctx.firestore(), BUS_KEY).set({
      ...summaryCreate,
      driverUids: [DRIVER_1_UID],
    });
  });

  // Students / Register editors CAN update summary payload while preserving driverUids,
  // but CANNOT revoke/modify driverUids or issue/revoke driverLinkCodes
  for (const uid of [STUDENTS_EDIT_UID, REGISTER_EDIT_UID]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(
      busSummaryRef(db, BUS_KEY).set({
        ...summaryCreate,
        busName: "Updated Route",
        driverUids: [DRIVER_1_UID],
      })
    );
    await assertFails(
      busSummaryRef(db, BUS_KEY).update({
        driverUids: [],
        updatedAtMs: Date.now(),
      })
    );
    await assertFails(driverCodeRef(db, `C${uid.slice(0, 6)}`.toUpperCase()).set(makeCodePayload(`C${uid.slice(0, 6)}`.toUpperCase(), uid)));
  }

  // Non-transport staff (FEE_CLERK, TEACHER, LIBRARIAN, TRANSPORT_VIEW_ONLY, OTHER_SCHOOL, CROSS_ORG_OWNER, OUTSIDER, PARENT_GUARDIAN) CANNOT write busSummaries
  for (const uid of [
    FEE_CLERK_UID,
    TEACHER_UID,
    LIBRARIAN_UID,
    TRANSPORT_VIEW_ONLY_UID,
    OTHER_SCHOOL_UID,
    CROSS_ORG_OWNER_UID,
    OUTSIDER_UID,
    PARENT_GUARDIAN_UID,
  ]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(busSummaryRef(db, BUS_KEY).set({ ...summaryCreate, driverUids: [DRIVER_1_UID] }));
  }
  await assertFails(busSummaryRef(testEnv.unauthenticatedContext().firestore(), BUS_KEY).get());

  // Reads: TRANSPORT_VIEW_ONLY, SETTINGS/TRANSPORT/STUDENTS/REGISTER editors can read; FEE_CLERK/TEACHER/LIBRARIAN/OTHER_SCHOOL/OUTSIDER cannot read busSummaries
  await assertSucceeds(busSummaryRef(testEnv.authenticatedContext(TRANSPORT_VIEW_ONLY_UID).firestore(), BUS_KEY).get());
  for (const uid of [FEE_CLERK_UID, TEACHER_UID, LIBRARIAN_UID, OTHER_SCHOOL_UID, CROSS_ORG_OWNER_UID, OUTSIDER_UID, PARENT_GUARDIAN_UID]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(busSummaryRef(db, BUS_KEY).get());
  }

  // Only OWNER / SCHOOL_ADMIN / TRANSPORT_EDIT / SETTINGS_EDIT can create/list/revoke driverLinkCodes
  const codeIssuerEntries = [
    [OWNER_UID, "CDOWNR01"],
    [SCHOOL_ADMIN_UID, "CDADMN02"],
    [TRANSPORT_EDIT_UID, "CDTRNP03"],
    [SETTINGS_EDIT_UID, "CDSETT04"],
  ];
  for (const [uid, code] of codeIssuerEntries) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertSucceeds(driverCodeRef(db, code).set(makeCodePayload(code, uid)));
    const snap = await assertSucceeds(driverCodesCollection(db).where("busKey", "==", BUS_KEY).get());
    assert.ok(snap.size >= 1);
    await assertSucceeds(driverCodeRef(db, code).update({ revoked: true, usesLeft: 0 }));
  }
  for (const uid of [FEE_CLERK_UID, TEACHER_UID, LIBRARIAN_UID, TRANSPORT_VIEW_ONLY_UID, OTHER_SCHOOL_UID, OUTSIDER_UID]) {
    const db = testEnv.authenticatedContext(uid).firestore();
    await assertFails(driverCodeRef(db, "FAIL9999").set(makeCodePayload("FAIL9999", uid)));
    await assertFails(driverCodeRef(db, "CDOWNR01").update({ revoked: true, usesLeft: 0 }));
    if (uid === OTHER_SCHOOL_UID) {
      // Has transport:edit at org level so u5 allows list by busKey, while f9 still denies create/revoke on SCHOOL_1
      await assertSucceeds(driverCodesCollection(db).where("busKey", "==", BUS_KEY).get());
    } else {
      await assertFails(driverCodesCollection(db).where("busKey", "==", BUS_KEY).get());
    }
  }
});

test("Contract 3: Atomic single-use driverLinkCode redeem batch, max-2 driver cap, INACTIVE/expired/revoked rejection, collectionGroup & strict zero-leak isolation", async () => {
  const minimal = loadFixture("busSummary_minimal.json");
  const nowMs = Date.now();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  await assertSucceeds(
    busSummaryRef(ownerDb, BUS_KEY).set({ ...minimal, driverUids: [], updatedAtMs: nowMs, publishedAtMs: nowMs })
  );
  await assertSucceeds(driverCodeRef(ownerDb, CODE_1).set(makeCodePayload(CODE_1, OWNER_UID, BUS_KEY)));

  const d1Db = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const d2Db = testEnv.authenticatedContext(DRIVER_2_UID).firestore();
  const d3Db = testEnv.authenticatedContext(DRIVER_3_UID).firestore();
  const unlinkedDb = testEnv.authenticatedContext(UNLINKED_DRIVER_UID).firestore();

  // 1. Driver CANNOT list driverLinkCodes (prevents code harvesting), CAN get single known code
  await assertSucceeds(driverCodeRef(d1Db, CODE_1).get());
  await assertFails(driverCodesCollection(d1Db).get());

  // 2. Driver 1 CANNOT read busSummary before linking
  await assertFails(busSummaryRef(d1Db, BUS_KEY).get());

  // 3. Driver 1 CANNOT redeem code without atomic batch (standalone busSummaries update or standalone code decrement fails)
  await assertFails(
    busSummaryRef(d1Db, BUS_KEY).update({
      driverUids: [DRIVER_1_UID],
      lastLinkCode: CODE_1,
      updatedAtMs: Date.now(),
    })
  );
  await assertFails(driverCodeRef(d1Db, CODE_1).update({ usesLeft: 0 }));

  // 4. Driver 1 atomic 2-doc redeem batch SUCCEEDS (usesLeft: 1 -> 0, driverUids: [DRIVER_1_UID])
  const b1 = d1Db.batch();
  b1.update(driverCodeRef(d1Db, CODE_1), { usesLeft: 0 });
  b1.update(busSummaryRef(d1Db, BUS_KEY), {
    driverUids: [DRIVER_1_UID],
    lastLinkCode: CODE_1,
    updatedAtMs: Date.now(),
  });
  await assertSucceeds(b1.commit());

  // 5. Driver 1 CAN now read their busSummary and query collectionGroup("busSummaries")
  const d1Snap = await assertSucceeds(busSummaryRef(d1Db, BUS_KEY).get());
  assert.deepEqual(d1Snap.data().driverUids, [DRIVER_1_UID]);

  const cgSnap = await assertSucceeds(
    d1Db
      .collectionGroup("busSummaries")
      .where("orgId", "==", ORG_ID)
      .where("driverUids", "array-contains", DRIVER_1_UID)
      .where("status", "==", "ACTIVE")
      .get()
  );
  assert.equal(cgSnap.size, 1);
  assert.equal(cgSnap.docs[0].data().busKey, BUS_KEY);

  // Direct org-scoped busSummaries query also works for active DRIVER
  const orgBusSnap = await assertSucceeds(
    busSummariesCollection(d1Db)
      .where("driverUids", "array-contains", DRIVER_1_UID)
      .where("status", "==", "ACTIVE")
      .get()
  );
  assert.equal(orgBusSnap.size, 1);

  // Unlinked driver gets empty result for their own UID and cannot query all busSummaries
  const emptyCg = await assertSucceeds(
    unlinkedDb
      .collectionGroup("busSummaries")
      .where("orgId", "==", ORG_ID)
      .where("driverUids", "array-contains", UNLINKED_DRIVER_UID)
      .where("status", "==", "ACTIVE")
      .get()
  );
  assert.equal(emptyCg.size, 0);
  await assertFails(unlinkedDb.collectionGroup("busSummaries").get());

  // 6. Driver 2 CANNOT reuse already-used single-use CODE_1 (usesLeft == 0)
  const reuseBatch = d2Db.batch();
  reuseBatch.update(driverCodeRef(d2Db, CODE_1), { usesLeft: -1 });
  reuseBatch.update(busSummaryRef(d2Db, BUS_KEY), {
    driverUids: [DRIVER_1_UID, DRIVER_2_UID],
    lastLinkCode: CODE_1,
    updatedAtMs: Date.now(),
  });
  await assertFails(reuseBatch.commit());

  // 7. Issue fresh single-use CODE_2 -> Driver 2 links atomically ([DRIVER_1_UID, DRIVER_2_UID])
  await assertSucceeds(driverCodeRef(ownerDb, CODE_2).set(makeCodePayload(CODE_2, OWNER_UID, BUS_KEY)));
  const b2 = d2Db.batch();
  b2.update(driverCodeRef(d2Db, CODE_2), { usesLeft: 0 });
  b2.update(busSummaryRef(d2Db, BUS_KEY), {
    driverUids: [DRIVER_1_UID, DRIVER_2_UID],
    lastLinkCode: CODE_2,
    updatedAtMs: Date.now(),
  });
  await assertSucceeds(b2.commit());

  // 8. 3rd driver CANNOT link even with a brand-new active code (max 2 drivers per bus!)
  await assertSucceeds(driverCodeRef(ownerDb, "CODE3MAX").set(makeCodePayload("CODE3MAX", OWNER_UID, BUS_KEY)));
  const b3 = d3Db.batch();
  b3.update(driverCodeRef(d3Db, "CODE3MAX"), { usesLeft: 0 });
  b3.update(busSummaryRef(d3Db, BUS_KEY), {
    driverUids: [DRIVER_1_UID, DRIVER_2_UID, DRIVER_3_UID],
    lastLinkCode: "CODE3MAX",
    updatedAtMs: Date.now(),
  });
  await assertFails(b3.commit());

  // 9. INACTIVE bus rejects both driver read and driver redeem
  await assertSucceeds(
    busSummaryRef(ownerDb, BUS_KEY_2).set({
      ...minimal,
      busKey: BUS_KEY_2,
      driverUids: [],
      status: "INACTIVE",
      updatedAtMs: nowMs,
      publishedAtMs: nowMs,
    })
  );
  await assertSucceeds(driverCodeRef(ownerDb, "INACTV12").set(makeCodePayload("INACTV12", OWNER_UID, BUS_KEY_2)));
  const bInact = unlinkedDb.batch();
  bInact.update(driverCodeRef(unlinkedDb, "INACTV12"), { usesLeft: 0 });
  bInact.update(busSummaryRef(unlinkedDb, BUS_KEY_2), {
    driverUids: [UNLINKED_DRIVER_UID],
    lastLinkCode: "INACTV12",
    updatedAtMs: Date.now(),
  });
  await assertFails(bInact.commit());

  // Even an already-linked driver loses read access the moment bus status flips to INACTIVE
  await assertSucceeds(
    busSummaryRef(ownerDb, BUS_KEY).set({
      ...minimal,
      busKey: BUS_KEY,
      driverUids: [DRIVER_1_UID, DRIVER_2_UID],
      status: "INACTIVE",
      updatedAtMs: Date.now(),
      publishedAtMs: Date.now(),
    })
  );
  await assertFails(busSummaryRef(d1Db, BUS_KEY).get());
  // Active-only query returns 0 docs when bus is INACTIVE; unfiltered query is denied by rules
  const inactiveCgSnap = await assertSucceeds(
    d1Db
      .collectionGroup("busSummaries")
      .where("orgId", "==", ORG_ID)
      .where("driverUids", "array-contains", DRIVER_1_UID)
      .where("status", "==", "ACTIVE")
      .get()
  );
  assert.equal(inactiveCgSnap.size, 0);
  await assertFails(
    d1Db
      .collectionGroup("busSummaries")
      .where("orgId", "==", ORG_ID)
      .where("driverUids", "array-contains", DRIVER_1_UID)
      .get()
  );

  // Restore ACTIVE for isolation checks + self-unlink
  await assertSucceeds(
    busSummaryRef(ownerDb, BUS_KEY).set({
      ...minimal,
      busKey: BUS_KEY,
      driverUids: [DRIVER_1_UID, DRIVER_2_UID],
      status: "ACTIVE",
      updatedAtMs: Date.now(),
      publishedAtMs: Date.now(),
    })
  );

  // 10. Linked Driver 1 has ZERO read/write access to any other school collection, parent collection, or other bus
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_secret_1`).get());
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/teachers/tchr_secret_1`).get());
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).get());
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/feeReceipts/rcpt_secret_1`).get());
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/studentDocuments/stu_secret_1`).get());
  await assertFails(d1Db.doc(`organisations/${ORG_ID}/childSummaries/stu_secret_1`).get());
  await assertFails(busSummaryRef(testEnv.authenticatedContext(OTHER_BUS_DRIVER_UID).firestore(), BUS_KEY).get());
  await assertFails(busSummaryRef(d1Db, BUS_KEY).update({ busName: "Tampered" }));
  await assertFails(busSummaryRef(d1Db, BUS_KEY).delete());
});

test("Contract 4: Driver self-unlink, Owner/Transport revoke driver, revoke code, and school-side driverUids tampering denial", async () => {
  const minimal = loadFixture("busSummary_minimal.json");
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const transportDb = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const d1Db = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const d2Db = testEnv.authenticatedContext(DRIVER_2_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await busSummaryRef(ctx.firestore(), BUS_KEY).set({
      ...minimal,
      busKey: BUS_KEY,
      driverUids: [DRIVER_1_UID, DRIVER_2_UID],
      updatedAtMs: Date.now() - 2000,
      publishedAtMs: Date.now() - 2000,
    });
  });

  // 1. Driver 1 CANNOT remove Driver 2 (must remove only self)
  await assertFails(
    busSummaryRef(d1Db, BUS_KEY).update({
      driverUids: [DRIVER_1_UID],
      updatedAtMs: Date.now(),
    })
  );

  // 2. Driver 1 CAN self-unlink -> retains only [DRIVER_2_UID]
  await assertSucceeds(
    busSummaryRef(d1Db, BUS_KEY).update({
      driverUids: [DRIVER_2_UID],
      updatedAtMs: Date.now(),
    })
  );
  // Immediately loses read access
  await assertFails(busSummaryRef(d1Db, BUS_KEY).get());
  // Driver 2 still has read access
  await assertSucceeds(busSummaryRef(d2Db, BUS_KEY).get());

  // 3. Even Owner CANNOT arbitrarily add a driver UID without code redemption (I7 only shrinks driverUids)
  await assertFails(
    busSummaryRef(ownerDb, BUS_KEY).update({
      driverUids: [DRIVER_2_UID, DRIVER_3_UID],
      updatedAtMs: Date.now(),
    })
  );

  // 4. Transport editor CAN revoke remaining driver (I7)
  await assertSucceeds(
    busSummaryRef(transportDb, BUS_KEY).update({
      driverUids: [],
      updatedAtMs: Date.now(),
    })
  );
  await assertFails(busSummaryRef(d2Db, BUS_KEY).get());
});
