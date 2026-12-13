/**
 * TASK M13 — Comprehensive Firestore rules tests for:
 *   1. DRIVER and HELPER roles in existing role allow-list (members, joinRequests, inviteCodes)
 *   2. Strict Transport membership gate across all 6 Transport paths:
 *      - busSummaries (get, org list, collectionGroup)
 *      - driverLinkCodes (redeem atomic batch)
 *      - busLive (get, start, ping, end, idempotent end on INACTIVE bus)
 *      - childBusStatus (get, list, create, update)
 *      - busTrips (get, list, create, idempotent update)
 *      - self-unlink preserved even when membership is missing/removed
 *   3. 40+ school-data isolation probes for active DRIVER and HELPER
 *   4. Part C optional write-once TTL Timestamp `expireAt` on childBusStatus and busTrips
 */

const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const rulesPkgDir = path.dirname(
  require.resolve("@firebase/rules-unit-testing/package.json")
);
const firebaseCompat = require(
  require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })
).default;
require(
  require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] })
);

const serverTs = () => firebaseCompat.firestore.FieldValue.serverTimestamp();
const deleteField = () => firebaseCompat.firestore.FieldValue.delete();
const tsFromMs = (ms) => firebaseCompat.firestore.Timestamp.fromMillis(ms);

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_m13";
const SCHOOL_1 = "sch_1";
const BUS_1 = "bus_m13_1";
const BUS_2 = "bus_m13_2";
const BUS_INACTIVE = "bus_m13_inactive";
const CHILD_1 = "stu_m13_1";
const CHILD_2 = "stu_m13_2";
const DAY_MS = 86_400_000;

const OWNER_UID = "m13_owner";
const TRANSPORT_EDIT_UID = "m13_transport_edit";
const DRIVER_ACTIVE_UID = "m13_driver_active";
const HELPER_ACTIVE_UID = "m13_helper_active";
const DRIVER_UNLINKED_UID = "m13_driver_unlinked";
const DRIVER_OTHER_BUS_UID = "m13_driver_other_bus";
const DRIVER_MISSING_MEMBER_UID = "m13_driver_missing_member";
const DRIVER_REMOVED_UID = "m13_driver_removed";
const OTHER_ROLE_LINKED_UID = "m13_other_role_linked";
const TEACHER_LINKED_UID = "m13_teacher_linked";
const OPERATOR_LINKED_UID = "m13_operator_linked";
const GUARDIAN_UID = "m13_guardian";
const NEW_JOINER_UID = "m13_new_joiner";

let testEnv;

function istDateIso(offsetDays = 0) {
  const d = new Date(Date.now() + 330 * 60_000 + offsetDays * DAY_MS);
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}-${String(
    d.getUTCDate()
  ).padStart(2, "0")}`;
}

function compactDate(iso) {
  return iso.replace(/-/g, "");
}

function makeAllNonePerms(overrides = {}) {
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
    role: "DRIVER",
    status: "active",
    allSchools: false,
    schools: [],
    permissions: makeAllNonePerms(),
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

function makeBusSummary(busKey, driverUids, overrides = {}) {
  const now = Date.now() - 2000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Sunrise Public School",
    busKey,
    busName: `Bus ${busKey}`,
    busNumber: "UP32 AB 1313",
    driverUids,
    childKeys: [CHILD_1, CHILD_2],
    childKeysTruncated: false,
    status: "ACTIVE",
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    routes: [
      {
        routeName: "Morning North",
        shift: "MORNING",
        stops: [
          {
            order: 1,
            stopName: "Gate 1",
            plannedTime: "07:30",
            lat: 28.6279,
            lng: 77.3649,
            students: [
              {
                childKey: CHILD_1,
                childName: "Aarav",
                className: "5",
                section: "A",
                rollNo: 1,
                guardianCount: 1,
              },
            ],
          },
        ],
      },
    ],
    ...overrides,
  };
}

function makeBusLive(busKey, driverUid, overrides = {}) {
  const now = Date.now();
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey,
    driverUid,
    tripId: "TRPM13000001",
    shift: "MORNING",
    status: "RUNNING",
    lat: 28.6279,
    lng: 77.3649,
    accuracyM: 12,
    speedKmh: 24,
    headingDeg: 180,
    nextStopOrder: 1,
    atStop: false,
    startedAtMs: now - 5000,
    updatedAtMs: now,
    serverTime: serverTs(),
    ...overrides,
  };
}

function makeBoarding(childKey, busKey, driverUid, overrides = {}) {
  const date = overrides.date || istDateIso(0);
  const now = Date.now() - 500;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    childKey,
    busKey,
    date,
    shift: "MORNING",
    tripId: "TRPM13000001",
    driverUid,
    status: "BOARDED",
    boardedAtMs: now - 1000,
    boardedStopOrder: 1,
    updatedAtMs: now,
    serverTime: serverTs(),
    expireAtMs: now + 8 * DAY_MS,
    ...overrides,
  };
}

function makeTrip(busKey, tripId, driverUid, overrides = {}) {
  const date = overrides.date || istDateIso(0);
  const now = Date.now() - 1000;
  const startedAtMs = now - 1_800_000;
  const endedAtMs = now;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey,
    tripId,
    driverUid,
    shift: "MORNING",
    date,
    startedAtMs,
    endedAtMs,
    endedBy: "DRIVER",
    distanceKm: 10.5,
    pingsSent: 110,
    stopsReached: [{ order: 1, arrivedAtMs: startedAtMs + 120_000, departedAtMs: startedAtMs + 180_000 }],
    boardedCount: 12,
    droppedCount: 12,
    absentCount: 1,
    expireAtMs: endedAtMs + 8 * DAY_MS,
    serverTime: serverTs(),
    ...overrides,
  };
}

async function seedWorld() {
  const ts = new Date(Date.now() - 20_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const orgRef = db.doc(`organisations/${ORG_ID}`);

    await orgRef.set({
      name: "Sunrise Education Trust",
      code: "sunrise-m13",
      ownerUid: OWNER_UID,
      contactMobile: "9000000000",
      contactEmail: "owner@sunrise.test",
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
    });

    await orgRef.collection("schools").doc(SCHOOL_1).set({
      schoolKey: SCHOOL_1,
      name: "Sunrise Public School",
      address: "Station Road",
      mobile: "9000000001",
      email: "sch1@sunrise.test",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });

    // Staff members
    await orgRef.collection("members").doc(OWNER_UID).set(
      makeMember(OWNER_UID, {
        role: "OWNER",
        allSchools: true,
        schools: [SCHOOL_1],
        permissions: makeAllNonePerms({
          students: "edit",
          studentRegister: "edit",
          marks: "edit",
          settings: "edit",
          members: "edit",
          fees: "edit",
          transport: "edit",
        }),
      })
    );
    await orgRef.collection("members").doc(TRANSPORT_EDIT_UID).set(
      makeMember(TRANSPORT_EDIT_UID, {
        role: "OFFICE_OPERATOR",
        schools: [SCHOOL_1],
        permissions: makeAllNonePerms({ transport: "edit" }),
      })
    );

    // Transport members
    await orgRef.collection("members").doc(DRIVER_ACTIVE_UID).set(
      makeMember(DRIVER_ACTIVE_UID, { role: "DRIVER", status: "active" })
    );
    await orgRef.collection("members").doc(HELPER_ACTIVE_UID).set(
      makeMember(HELPER_ACTIVE_UID, { role: "HELPER", status: "active" })
    );
    await orgRef.collection("members").doc(DRIVER_UNLINKED_UID).set(
      makeMember(DRIVER_UNLINKED_UID, { role: "DRIVER", status: "active" })
    );
    await orgRef.collection("members").doc(DRIVER_OTHER_BUS_UID).set(
      makeMember(DRIVER_OTHER_BUS_UID, { role: "DRIVER", status: "active" })
    );
    await orgRef.collection("members").doc(DRIVER_REMOVED_UID).set(
      makeMember(DRIVER_REMOVED_UID, { role: "DRIVER", status: "removed" })
    );
    // Intentionally NO member doc for DRIVER_MISSING_MEMBER_UID!

    // Active non-transport school staff roles (for role-gate rejection tests)
    await orgRef.collection("members").doc(OTHER_ROLE_LINKED_UID).set(
      makeMember(OTHER_ROLE_LINKED_UID, { role: "OTHER", status: "active", schools: [SCHOOL_1] })
    );
    await orgRef.collection("members").doc(TEACHER_LINKED_UID).set(
      makeMember(TEACHER_LINKED_UID, {
        role: "TEACHER",
        status: "active",
        schools: [SCHOOL_1],
        permissions: makeAllNonePerms({ marks: "edit" }),
      })
    );
    await orgRef.collection("members").doc(OPERATOR_LINKED_UID).set(
      makeMember(OPERATOR_LINKED_UID, {
        role: "OFFICE_OPERATOR",
        status: "active",
        schools: [SCHOOL_1],
        permissions: makeAllNonePerms({ fees: "edit" }),
      })
    );

    // Buses
    await orgRef.collection("busSummaries").doc(BUS_1).set(
      makeBusSummary(BUS_1, [DRIVER_ACTIVE_UID, HELPER_ACTIVE_UID])
    );
    await orgRef.collection("busSummaries").doc(BUS_2).set(
      makeBusSummary(BUS_2, [DRIVER_OTHER_BUS_UID])
    );
    await orgRef.collection("busSummaries").doc(BUS_INACTIVE).set(
      makeBusSummary(BUS_INACTIVE, [DRIVER_ACTIVE_UID], { status: "INACTIVE" })
    );

    await orgRef.collection("busViewers").doc(BUS_1).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      busKey: BUS_1,
      guardianUids: [GUARDIAN_UID],
      truncated: false,
      updatedAtMs: Date.now() - 1000,
    });

    await orgRef.collection("childSummaries").doc(CHILD_1).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      schoolId: SCHOOL_1,
      schoolDisplayName: "Sunrise Public School",
      childKey: CHILD_1,
      childName: "Aarav",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      readOnlyUntilMs: 0,
      guardianUids: [GUARDIAN_UID],
      updatedAtMs: Date.now() - 1000,
      publishedAtMs: Date.now() - 1000,
      summaryHash: "fedcba9876543210fedcba9876543210",
      truncated: false,
      transport: { route: "Morning North", stop: "Gate 1", mode: "BOTH", busKey: BUS_1 },
    });

    // Sensitive school documents across collections for 40+ isolation tests
    await orgRef.collection(`schools/${SCHOOL_1}/students`).doc(CHILD_1).set({
      name: "Aarav",
      mobile: "9999988888",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      updatedAt: ts,
    });
    await orgRef.collection(`schools/${SCHOOL_1}/marks`).doc("mk_1").set({
      studentId: CHILD_1,
      examName: "Unit 1",
      updatedAt: ts,
    });
    await orgRef.collection(`schools/${SCHOOL_1}/attendance`).doc("att_1").set({
      dateIso: istDateIso(0),
      className: "5",
      updatedAt: ts,
    });
    await orgRef.collection(`schools/${SCHOOL_1}/classDiary`).doc("cd_1").set({
      className: "5",
      note: "Homework",
      updatedAt: ts,
    });
    await orgRef.collection("teachers").doc("tchr_1").set({
      name: "Mrs Sharma",
      mobile: "9888877777",
      updatedAt: ts,
    });
    await orgRef.collection("feeStructures").doc("fs_1").set({
      schoolId: SCHOOL_1,
      className: "5",
      updatedAt: ts,
    });
    await orgRef.collection("feeReceipts").doc("rcpt_1").set({
      schoolId: SCHOOL_1,
      studentId: CHILD_1,
      amountPaid: 2500,
      updatedAt: ts,
    });
    await orgRef.collection("studentFeeLedgers").doc("led_1").set({
      schoolId: SCHOOL_1,
      studentId: CHILD_1,
      updatedAt: ts,
    });
    await orgRef.collection("studentDocuments").doc(CHILD_1).set({
      schoolId: SCHOOL_1,
      studentId: CHILD_1,
      entries: {},
      updatedAt: ts,
    });
    await orgRef.collection("stockItems").doc("stk_1").set({
      schoolId: SCHOOL_1,
      name: "Notebook",
      updatedAt: ts,
    });
    await orgRef.collection("parentLinkCodes").doc("PLNK1234").set({
      code: "PLNK1234",
      orgId: ORG_ID,
      schoolId: SCHOOL_1,
      childKey: CHILD_1,
      usesLeft: 1,
      maxUses: 1,
      revoked: false,
      expiresAtMs: Date.now() + DAY_MS,
      createdBy: OWNER_UID,
      createdAtMs: Date.now() - 1000,
    });
    await orgRef.collection("auditLog").doc("aud_1").set({
      actorUid: OWNER_UID,
      action: "INIT",
      schoolId: SCHOOL_1,
      createdAt: ts,
    });
  });
}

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await seedWorld();
});

test("M13.1 Role allow-list: DRIVER and HELPER in members, joinRequests, and inviteCodes", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const joinerDb = testEnv.authenticatedContext(NEW_JOINER_UID).firestore();
  const driverDb = testEnv.authenticatedContext(DRIVER_ACTIVE_UID).firestore();
  const orgP = `organisations/${ORG_ID}`;
  const ts = new Date();

  // Owner can create/update DRIVER and HELPER members
  await assertSucceeds(
    ownerDb.doc(`${orgP}/members/new_drv_1`).set(
      makeMember("new_drv_1", { role: "DRIVER", status: "active" })
    )
  );
  await assertSucceeds(
    ownerDb.doc(`${orgP}/members/new_hlp_1`).set(
      makeMember("new_hlp_1", { role: "HELPER", status: "active" })
    )
  );
  // Invalid role is rejected
  await assertFails(
    ownerDb.doc(`${orgP}/members/new_bad_1`).set(
      makeMember("new_bad_1", { role: "SUPER_DRIVER", status: "active" })
    )
  );
  // Driver cannot self-promote or edit own member role/permissions
  await assertFails(
    driverDb.doc(`${orgP}/members/${DRIVER_ACTIVE_UID}`).update({ role: "OWNER" })
  );
  await assertFails(
    driverDb.doc(`${orgP}/members/${DRIVER_ACTIVE_UID}`).update({
      role: "OFFICE_OPERATOR",
      permissions: makeAllNonePerms({ students: "edit" }),
    })
  );
  // Joiner can request DRIVER or HELPER role in joinRequests (docId == uid)
  await assertSucceeds(
    joinerDb.doc(`${orgP}/joinRequests/${NEW_JOINER_UID}`).set({
      uid: NEW_JOINER_UID,
      name: "Ramesh Driver",
      email: "ramesh@school.example",
      phone: "9876543210",
      requestedRole: "DRIVER",
      message: "Route 1 Driver",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Joiner can update pending joinRequest to HELPER (keeping immutable email unchanged)
  await assertSucceeds(
    joinerDb.doc(`${orgP}/joinRequests/${NEW_JOINER_UID}`).set({
      uid: NEW_JOINER_UID,
      name: "Suresh Helper",
      email: "ramesh@school.example",
      phone: "9876543211",
      requestedRole: "HELPER",
      message: "Route 1 Attendant",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Joiner CANNOT request OWNER role
  await assertFails(
    joinerDb.doc(`${orgP}/joinRequests/${NEW_JOINER_UID}`).set({
      uid: NEW_JOINER_UID,
      name: "Bad Role",
      email: "bad@school.example",
      phone: "9876543212",
      requestedRole: "OWNER",
      message: "Nope",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can create DRIVER and HELPER invite codes
  const futureExp = new Date(Date.now() + 7 * DAY_MS);
  await assertSucceeds(
    ownerDb.doc(`${orgP}/inviteCodes/DRVINV01`).set({
      code: "DRVINV01",
      orgId: ORG_ID,
      orgName: "Sunrise Education Trust",
      presetRole: "DRIVER",
      allSchools: false,
      schools: [],
      permissions: makeAllNonePerms(),
      expiresAt: futureExp,
      usedByUid: "",
      createdByUid: OWNER_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.doc(`${orgP}/inviteCodes/HLPINV01`).set({
      code: "HLPINV01",
      orgId: ORG_ID,
      orgName: "Sunrise Education Trust",
      presetRole: "HELPER",
      allSchools: false,
      schools: [],
      permissions: makeAllNonePerms(),
      expiresAt: futureExp,
      usedByUid: "",
      createdByUid: OWNER_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    ownerDb.doc(`${orgP}/inviteCodes/BADINV01`).set({
      code: "BADINV01",
      orgId: ORG_ID,
      orgName: "Sunrise Education Trust",
      presetRole: "INVALID_ROLE",
      allSchools: false,
      schools: [],
      permissions: makeAllNonePerms(),
      expiresAt: futureExp,
      usedByUid: "",
      createdByUid: OWNER_UID,
      createdAt: ts,
    })
  );
});

test("M13.2 Strict membership gate matrix across all 6 Transport paths + self-unlink", async () => {
  const orgP = `organisations/${ORG_ID}`;
  const todayIso = istDateIso(0);
  const cbsId = `${CHILD_1}_${compactDate(todayIso)}`;
  const tripId = "TRPM13MATR01";
  const tripDocId = `${BUS_1}_${tripId}`;

  // Seed one busLive, one childBusStatus, one busTrip owned by DRIVER_ACTIVE_UID
  const driverDb = testEnv.authenticatedContext(DRIVER_ACTIVE_UID).firestore();
  const helperDb = testEnv.authenticatedContext(HELPER_ACTIVE_UID).firestore();
  const unlinkedDb = testEnv.authenticatedContext(DRIVER_UNLINKED_UID).firestore();
  const otherBusDb = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const missingDb = testEnv.authenticatedContext(DRIVER_MISSING_MEMBER_UID).firestore();
  const removedDb = testEnv.authenticatedContext(DRIVER_REMOVED_UID).firestore();
  const otherRoleDb = testEnv.authenticatedContext(OTHER_ROLE_LINKED_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_LINKED_UID).firestore();
  const operatorDb = testEnv.authenticatedContext(OPERATOR_LINKED_UID).firestore();
  const guardianDb = testEnv.authenticatedContext(GUARDIAN_UID).firestore();
  const transportEditDb = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();

  // 1) Active DRIVER and Active HELPER can read busSummaries (get, org list, org-scoped collectionGroup)
  for (const [uid, db] of [
    [DRIVER_ACTIVE_UID, driverDb],
    [HELPER_ACTIVE_UID, helperDb],
  ]) {
    await assertSucceeds(db.doc(`${orgP}/busSummaries/${BUS_1}`).get());
    const orgList = await assertSucceeds(
      db
        .collection(`${orgP}/busSummaries`)
        .where("driverUids", "array-contains", uid)
        .where("status", "==", "ACTIVE")
        .get()
    );
    assert.equal(orgList.size, 1);
    const cgList = await assertSucceeds(
      db
        .collectionGroup("busSummaries")
        .where("orgId", "==", ORG_ID)
        .where("driverUids", "array-contains", uid)
        .where("status", "==", "ACTIVE")
        .get()
    );
    assert.equal(cgList.size, 1);
  }

  // Unscoped collectionGroup("busSummaries") without orgId is denied (cannot statically verify membership)
  await assertFails(
    driverDb
      .collectionGroup("busSummaries")
      .where("driverUids", "array-contains", DRIVER_ACTIVE_UID)
      .where("status", "==", "ACTIVE")
      .get()
  );

  // Active DRIVER can START/PING busLive, CREATE/UPDATE childBusStatus, CREATE/UPDATE busTrips
  await assertSucceeds(
    driverDb.doc(`${orgP}/busLive/${BUS_1}`).set(makeBusLive(BUS_1, DRIVER_ACTIVE_UID))
  );
  await assertSucceeds(
    driverDb.doc(`${orgP}/busLive/${BUS_1}`).update({
      lat: 28.63,
      lng: 77.37,
      updatedAtMs: Date.now() + 100,
      serverTime: serverTs(),
    })
  );
  await assertSucceeds(
    driverDb.doc(`${orgP}/childBusStatus/${cbsId}`).set(
      makeBoarding(CHILD_1, BUS_1, DRIVER_ACTIVE_UID)
    )
  );
  await assertSucceeds(
    driverDb.doc(`${orgP}/childBusStatus/${cbsId}`).update({
      status: "DROPPED",
      droppedAtMs: Date.now() + 200,
      droppedStopOrder: 2,
      updatedAtMs: Date.now() + 200,
      serverTime: serverTs(),
    })
  );
  const validTrip = makeTrip(BUS_1, tripId, DRIVER_ACTIVE_UID);
  await assertSucceeds(driverDb.doc(`${orgP}/busTrips/${tripDocId}`).set(validTrip));
  await assertSucceeds(
    driverDb.doc(`${orgP}/busTrips/${tripDocId}`).set({ ...validTrip, serverTime: serverTs() })
  );

  // Active HELPER linked to BUS_1 can READ busLive/childBusStatus/busTrips AND write own childBusStatus/busTrips
  await assertSucceeds(helperDb.doc(`${orgP}/busLive/${BUS_1}`).get());
  await assertSucceeds(helperDb.doc(`${orgP}/childBusStatus/${cbsId}`).get());
  await assertSucceeds(
    helperDb.collection(`${orgP}/childBusStatus`).where("busKey", "==", BUS_1).get()
  );
  await assertSucceeds(helperDb.doc(`${orgP}/busTrips/${tripDocId}`).get());
  await assertSucceeds(
    helperDb.collection(`${orgP}/busTrips`).where("busKey", "==", BUS_1).get()
  );
  const cbsChild2 = `${CHILD_2}_${compactDate(todayIso)}`;
  await assertSucceeds(
    helperDb.doc(`${orgP}/childBusStatus/${cbsChild2}`).set(
      makeBoarding(CHILD_2, BUS_1, HELPER_ACTIVE_UID)
    )
  );
  const helperTripId = "TRPM13HLPR01";
  await assertSucceeds(
    helperDb.doc(`${orgP}/busTrips/${BUS_1}_${helperTripId}`).set(
      makeTrip(BUS_1, helperTripId, HELPER_ACTIVE_UID)
    )
  );

  // Unlinked & wrong-bus active DRIVERs are DENIED on BUS_1
  for (const db of [unlinkedDb, otherBusDb]) {
    await assertFails(db.doc(`${orgP}/busSummaries/${BUS_1}`).get());
    await assertFails(db.doc(`${orgP}/busLive/${BUS_1}`).get());
    await assertFails(db.doc(`${orgP}/childBusStatus/${cbsId}`).get());
    await assertFails(db.doc(`${orgP}/busTrips/${tripDocId}`).get());
  }

  // Staff (transport:edit) and Guardian access remains unchanged
  await assertSucceeds(transportEditDb.doc(`${orgP}/busLive/${BUS_1}`).get());
  await assertSucceeds(transportEditDb.doc(`${orgP}/childBusStatus/${cbsId}`).get());
  await assertSucceeds(transportEditDb.doc(`${orgP}/busTrips/${tripDocId}`).get());
  await assertSucceeds(guardianDb.doc(`${orgP}/busLive/${BUS_1}`).get());
  await assertSucceeds(guardianDb.doc(`${orgP}/childBusStatus/${cbsId}`).get());

  // 2) Now test every ineligible actor even when forcibly placed in busSummaries.driverUids!
  const ineligibleActors = [
    ["MISSING_MEMBER", DRIVER_MISSING_MEMBER_UID, missingDb],
    ["REMOVED_DRIVER", DRIVER_REMOVED_UID, removedDb],
    ["OTHER_ROLE", OTHER_ROLE_LINKED_UID, otherRoleDb],
    ["TEACHER_ROLE", TEACHER_LINKED_UID, teacherDb],
    ["OPERATOR_ROLE", OPERATOR_LINKED_UID, operatorDb],
  ];

  for (const [label, uid, db] of ineligibleActors) {
    // Seed a bus where this ineligible uid is in driverUids AND owns a busLive doc
    const testBus = `bus_gate_${label.toLowerCase()}`;
    const testCode = `CODE${label.slice(0, 4)}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const adminDb = ctx.firestore();
      await adminDb.doc(`${orgP}/busSummaries/${testBus}`).set(
        makeBusSummary(testBus, [uid])
      );
      await adminDb.doc(`${orgP}/busLive/${testBus}`).set(
        makeBusLive(testBus, uid, { serverTime: new Date() })
      );
      await adminDb.doc(`${orgP}/childBusStatus/${CHILD_1}_${compactDate(todayIso)}`).set(
        makeBoarding(CHILD_1, testBus, uid, { serverTime: new Date() })
      );
      await adminDb.doc(`${orgP}/busTrips/${testBus}_TRPGATE00001`).set(
        makeTrip(testBus, "TRPGATE00001", uid, { serverTime: new Date() })
      );
      // Also a bus with empty driverUids + valid link code for redeem-batch denial
      await adminDb.doc(`${orgP}/busSummaries/${testBus}_empty`).set(
        makeBusSummary(`${testBus}_empty`, [])
      );
      await adminDb.doc(`${orgP}/driverLinkCodes/${testCode}`).set({
        code: testCode,
        orgId: ORG_ID,
        schoolId: SCHOOL_1,
        busKey: `${testBus}_empty`,
        expiresAtMs: Date.now() + 7 * DAY_MS,
        usesLeft: 1,
        maxUses: 1,
        revoked: false,
        createdBy: OWNER_UID,
        createdAtMs: Date.now() - 1000,
      });
    });

    // All 6 Transport paths MUST DENY this ineligible actor:
    await assertFails(db.doc(`${orgP}/busSummaries/${testBus}`).get());
    await assertFails(
      db.collection(`${orgP}/busSummaries`).where("driverUids", "array-contains", uid).where("status", "==", "ACTIVE").get()
    );
    await assertFails(
      db.collectionGroup("busSummaries").where("orgId", "==", ORG_ID).where("driverUids", "array-contains", uid).where("status", "==", "ACTIVE").get()
    );
    // Redeem batch denied
    const redeemBatch = db.batch();
    redeemBatch.update(db.doc(`${orgP}/driverLinkCodes/${testCode}`), { usesLeft: 0 });
    redeemBatch.update(db.doc(`${orgP}/busSummaries/${testBus}_empty`), {
      driverUids: [uid],
      lastLinkCode: testCode,
      updatedAtMs: Date.now(),
    });
    await assertFails(redeemBatch.commit());

    // busLive get / update PING / update END denied
    await assertFails(db.doc(`${orgP}/busLive/${testBus}`).get());
    await assertFails(
      db.doc(`${orgP}/busLive/${testBus}`).update({
        lat: 28.64,
        lng: 77.38,
        updatedAtMs: Date.now() + 500,
        serverTime: serverTs(),
      })
    );
    await assertFails(
      db.doc(`${orgP}/busLive/${testBus}`).update({
        status: "ENDED",
        updatedAtMs: Date.now() + 600,
        serverTime: serverTs(),
        lat: deleteField(),
        lng: deleteField(),
        accuracyM: deleteField(),
        speedKmh: deleteField(),
        headingDeg: deleteField(),
        nextStopOrder: deleteField(),
        atStop: deleteField(),
      })
    );

    // childBusStatus get / list / create / update denied
    await assertFails(db.doc(`${orgP}/childBusStatus/${CHILD_1}_${compactDate(todayIso)}`).get());
    await assertFails(
      db.collection(`${orgP}/childBusStatus`).where("busKey", "==", testBus).get()
    );
    await assertFails(
      db.doc(`${orgP}/childBusStatus/${CHILD_2}_${compactDate(todayIso)}`).set(
        makeBoarding(CHILD_2, testBus, uid)
      )
    );
    await assertFails(
      db.doc(`${orgP}/childBusStatus/${CHILD_1}_${compactDate(todayIso)}`).update({
        status: "DROPPED",
        droppedAtMs: Date.now() + 500,
        updatedAtMs: Date.now() + 500,
        serverTime: serverTs(),
      })
    );

    // busTrips get / list / create / update denied
    await assertFails(db.doc(`${orgP}/busTrips/${testBus}_TRPGATE00001`).get());
    await assertFails(
      db.collection(`${orgP}/busTrips`).where("busKey", "==", testBus).get()
    );
    await assertFails(
      db.doc(`${orgP}/busTrips/${testBus}_TRPGATE00002`).set(
        makeTrip(testBus, "TRPGATE00002", uid)
      )
    );

    // CRITICAL: Self-unlink MUST STILL SUCCEED even for missing/removed/other-role uid!
    await assertSucceeds(
      db.doc(`${orgP}/busSummaries/${testBus}`).update({
        driverUids: [],
        updatedAtMs: Date.now() + 1000,
      })
    );
  }

  // 3) Idempotent END on busLive still allowed when bus turns INACTIVE mid-trip for an ACTIVE DRIVER
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`${orgP}/busLive/${BUS_INACTIVE}`).set(
      makeBusLive(BUS_INACTIVE, DRIVER_ACTIVE_UID, { serverTime: new Date() })
    );
  });
  // Cannot PING an INACTIVE bus
  await assertFails(
    driverDb.doc(`${orgP}/busLive/${BUS_INACTIVE}`).update({
      lat: 28.65,
      lng: 77.39,
      updatedAtMs: Date.now() + 500,
      serverTime: serverTs(),
    })
  );
  // CAN cleanly END an INACTIVE bus while member is still active DRIVER
  await assertSucceeds(
    driverDb.doc(`${orgP}/busLive/${BUS_INACTIVE}`).update({
      status: "ENDED",
      updatedAtMs: Date.now() + 600,
      serverTime: serverTs(),
      lat: deleteField(),
      lng: deleteField(),
      accuracyM: deleteField(),
      speedKmh: deleteField(),
      headingDeg: deleteField(),
      nextStopOrder: deleteField(),
      atStop: deleteField(),
    })
  );
});

test("M13.3 40+ school-data isolation probes for active DRIVER and active HELPER", async () => {
  const orgP = `organisations/${ORG_ID}`;
  const s1P = `${orgP}/schools/${SCHOOL_1}`;
  const driverDb = testEnv.authenticatedContext(DRIVER_ACTIVE_UID).firestore();
  const helperDb = testEnv.authenticatedContext(HELPER_ACTIVE_UID).firestore();
  const ts = new Date();

  let probeCount = 0;
  for (const db of [driverDb, helperDb]) {
    // 13 read probes per role (= 26 read probes)
    const readTargets = [
      `${s1P}/students/${CHILD_1}`,
      `${s1P}/marks/mk_1`,
      `${s1P}/attendance/att_1`,
      `${s1P}/classDiary/cd_1`,
      `${orgP}/teachers/tchr_1`,
      `${orgP}/feeStructures/fs_1`,
      `${orgP}/feeReceipts/rcpt_1`,
      `${orgP}/studentFeeLedgers/led_1`,
      `${orgP}/studentDocuments/${CHILD_1}`,
      `${orgP}/stockItems/stk_1`,
      `${orgP}/childSummaries/${CHILD_1}`,
      `${orgP}/busViewers/${BUS_1}`,
      `${orgP}/auditLog/aud_1`,
      `${orgP}/members/${OWNER_UID}`,
    ];
    for (const docPath of readTargets) {
      await assertFails(db.doc(docPath).get());
      probeCount++;
    }

    // 10 write probes per role (= 20 write probes)
    const writeTargets = [
      `${s1P}/students/stu_hack`,
      `${s1P}/marks/mk_hack`,
      `${s1P}/attendance/att_hack`,
      `${s1P}/classDiary/cd_hack`,
      `${orgP}/teachers/tchr_hack`,
      `${orgP}/feeReceipts/rcpt_hack`,
      `${orgP}/studentDocuments/stu_hack`,
      `${orgP}/stockItems/stk_hack`,
      `${orgP}/childSummaries/ch_hack`,
      `${orgP}/busViewers/${BUS_1}`,
    ];
    for (const docPath of writeTargets) {
      await assertFails(db.doc(docPath).set({ hacked: true, updatedAt: ts }));
      probeCount++;
    }
  }
  assert.ok(probeCount >= 40, `Expected >= 40 isolation probes, ran ${probeCount}`);
});

test("M13.4 Part C optional write-once TTL Timestamp expireAt on childBusStatus and busTrips", async () => {
  const orgP = `organisations/${ORG_ID}`;
  const driverDb = testEnv.authenticatedContext(DRIVER_ACTIVE_UID).firestore();
  const todayIso = istDateIso(0);
  const yestIso = istDateIso(-1);
  const now = Date.now() - 1000;
  const expMs = now + 8 * DAY_MS;

  // --- childBusStatus ---
  // 1) Omitted expireAt -> ALLOW
  const cbsNoExp = `${CHILD_1}_${compactDate(yestIso)}`;
  await assertSucceeds(
    driverDb.doc(`${orgP}/childBusStatus/${cbsNoExp}`).set(
      makeBoarding(CHILD_1, BUS_1, DRIVER_ACTIVE_UID, { date: yestIso, expireAtMs: expMs })
    )
  );
  // 2) Matching Timestamp expireAt -> ALLOW
  const cbsWithExp = `${CHILD_1}_${compactDate(todayIso)}`;
  await assertSucceeds(
    driverDb.doc(`${orgP}/childBusStatus/${cbsWithExp}`).set(
      makeBoarding(CHILD_1, BUS_1, DRIVER_ACTIVE_UID, {
        date: todayIso,
        expireAtMs: expMs,
        expireAt: tsFromMs(expMs),
      })
    )
  );
  // 3) Mismatched Timestamp expireAt (differs from expireAtMs) -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${CHILD_2}_${compactDate(todayIso)}`).set(
      makeBoarding(CHILD_2, BUS_1, DRIVER_ACTIVE_UID, {
        date: todayIso,
        expireAtMs: expMs,
        expireAt: tsFromMs(expMs + 60_000),
      })
    )
  );
  // 4) Wrong type expireAt (int or string) -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${CHILD_2}_${compactDate(todayIso)}`).set(
      makeBoarding(CHILD_2, BUS_1, DRIVER_ACTIVE_UID, {
        date: todayIso,
        expireAtMs: expMs,
        expireAt: expMs,
      })
    )
  );
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${CHILD_2}_${compactDate(todayIso)}`).set(
      makeBoarding(CHILD_2, BUS_1, DRIVER_ACTIVE_UID, {
        date: todayIso,
        expireAtMs: expMs,
        expireAt: "2026-12-21T00:00:00Z",
      })
    )
  );
  // 5) Update preserving write-once expireAt -> ALLOW
  await assertSucceeds(
    driverDb.doc(`${orgP}/childBusStatus/${cbsWithExp}`).update({
      status: "DROPPED",
      droppedAtMs: now + 500,
      droppedStopOrder: 2,
      updatedAtMs: now + 500,
      serverTime: serverTs(),
    })
  );
  // 6) Update mutating or deleting expireAt -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${cbsWithExp}`).update({
      expireAt: tsFromMs(expMs + 1000),
      updatedAtMs: now + 600,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${cbsWithExp}`).update({
      expireAt: deleteField(),
      updatedAtMs: now + 700,
      serverTime: serverTs(),
    })
  );
  // 7) Update adding expireAt to doc created without it -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/childBusStatus/${cbsNoExp}`).update({
      expireAt: tsFromMs(expMs),
      updatedAtMs: now + 800,
      serverTime: serverTs(),
    })
  );

  // --- busTrips ---
  // 1) Omitted expireAt -> ALLOW
  const tripNoExp = makeTrip(BUS_1, "TRPM13EXP001", DRIVER_ACTIVE_UID, { expireAtMs: expMs });
  await assertSucceeds(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP001`).set(tripNoExp)
  );
  // 2) Matching Timestamp expireAt -> ALLOW
  const tripWithExp = makeTrip(BUS_1, "TRPM13EXP002", DRIVER_ACTIVE_UID, {
    expireAtMs: expMs,
    expireAt: tsFromMs(expMs),
  });
  await assertSucceeds(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP002`).set(tripWithExp)
  );
  // 3) Idempotent update preserving expireAt -> ALLOW
  await assertSucceeds(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP002`).set({
      ...tripWithExp,
      serverTime: serverTs(),
    })
  );
  // 4) Mismatched Timestamp expireAt -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP003`).set(
      makeTrip(BUS_1, "TRPM13EXP003", DRIVER_ACTIVE_UID, {
        expireAtMs: expMs,
        expireAt: tsFromMs(expMs + 60_000),
      })
    )
  );
  // 5) Wrong type expireAt (int) -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP004`).set(
      makeTrip(BUS_1, "TRPM13EXP004", DRIVER_ACTIVE_UID, {
        expireAtMs: expMs,
        expireAt: expMs,
      })
    )
  );
  // 6) Update mutating expireAt -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP002`).update({
      expireAt: tsFromMs(expMs + 1000),
      serverTime: serverTs(),
    })
  );
  // 7) Update adding expireAt to doc without it -> DENY
  await assertFails(
    driverDb.doc(`${orgP}/busTrips/${BUS_1}_TRPM13EXP001`).update({
      expireAt: tsFromMs(expMs),
      serverTime: serverTs(),
    })
  );
});
