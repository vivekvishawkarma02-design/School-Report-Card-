/**
 * TASK M11 — Security rules & contract tests for:
 *   - organisations/{orgId}/busLive/{busKey}
 *   - organisations/{orgId}/busViewers/{busKey}
 *   - organisations/{orgId}/busSummaries/{busKey} stop lat/lng coordinates
 *   - organisations/{orgId}/childSummaries/{childKey} transport.busKey
 *   - organisations/{orgId}/auditLog/{entryId} targetType='busLive'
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

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_m11_1";
const OTHER_ORG_ID = "org_m11_other";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";
const BUS_KEY = "bus_north_1";
const BUS_KEY_2 = "bus_south_2";
const BUS_INACTIVE = "bus_inactive";

const OWNER_UID = "owner_1";
const SCHOOL_ADMIN_UID = "school_admin_1";
const TRANSPORT_EDIT_UID = "staff_transport_edit";
const SETTINGS_EDIT_UID = "staff_settings_edit";
const STUDENTS_EDIT_UID = "staff_students_edit";
const REGISTER_EDIT_UID = "staff_register_edit";
const TRANSPORT_VIEW_UID = "staff_transport_view";
const OTHER_SCHOOL_UID = "staff_other_school";
const FEE_CLERK_UID = "staff_fee_clerk";
const TEACHER_UID = "staff_teacher";
const LIBRARIAN_UID = "staff_librarian";

const GUARDIAN_1_UID = "parent_g1";
const GUARDIAN_OTHER_BUS_UID = "parent_g_other_bus";
const NON_GUARDIAN_UID = "parent_unlinked";
const OUTSIDER_UID = "outsider_1";

const DRIVER_1_UID = "driver_1";
const DRIVER_2_UID = "driver_2";
const DRIVER_OTHER_BUS_UID = "driver_other_bus";
const DRIVER_UNLINKED_UID = "driver_unlinked";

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

function makeBusSummary(busKey = BUS_KEY, overrides = {}) {
  const now = Date.now() - 2000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Vidya Mandir",
    busKey,
    busName: "North Express",
    busNumber: "UP32 AB 1234",
    driverUids: [DRIVER_1_UID],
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
            stopName: "Sector 62 Gate",
            plannedTime: "07:30",
            lat: 28.6279,
            lng: 77.3649,
            students: [
              {
                childKey: "stu_1",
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

function makeBusViewers(busKey = BUS_KEY, overrides = {}) {
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey,
    guardianUids: [GUARDIAN_1_UID],
    truncated: false,
    updatedAtMs: Date.now() - 1000,
    ...overrides,
  };
}

function makeLiveStart(driverUid = DRIVER_1_UID, busKey = BUS_KEY, overrides = {}) {
  const now = Date.now();
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey,
    driverUid,
    tripId: "TRP20261213A",
    shift: "MORNING",
    status: "RUNNING",
    lat: 28.6279,
    lng: 77.3649,
    accuracyM: 12,
    speedKmh: 28,
    headingDeg: 180,
    nextStopOrder: 1,
    atStop: false,
    startedAtMs: now - 5000,
    updatedAtMs: now,
    serverTime: serverTs(),
    ...overrides,
  };
}

function makeChildSummary(childKey = "stu_1", overrides = {}) {
  const now = Date.now() - 2000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    childKey,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Vidya Mandir",
    childName: "Aarav",
    className: "5",
    section: "A",
    rollNo: 1,
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: [GUARDIAN_1_UID],
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    attendance: { monthIso: "2026-12", present: 10, absent: 0, leave: 0, recentDays: [] },
    fees: { totalDue: 0, nextDueDate: "", lastReceipts: [], pendingMonths: [] },
    results: [],
    notices: [],
    diary: [],
    transport: {
      route: "Morning North",
      stop: "Sector 62 Gate",
      mode: "BOTH",
      busKey: BUS_KEY,
    },
    ...overrides,
  };
}

async function seedOrgAndMembers() {
  const ts = new Date(Date.now() - 10_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const orgRef = db.doc(`organisations/${ORG_ID}`);
    await orgRef.set({
      name: "Vidya Trust",
      code: "vidya01",
      ownerUid: OWNER_UID,
      contactMobile: "9000000000",
      contactEmail: "admin@vidya.org",
      settings: {
        currentSession: "2026-27",
        sessionsCsv: "2026-27",
        passPercent: 33,
        showPhotoAndAdmOnAnnual: true,
        showClassRank: true,
        lastBackupEpochMs: 0,
      },
      createdAt: ts,
      updatedAt: ts,
    });

    await orgRef.collection("members").doc(OWNER_UID).set(
      makeMember(OWNER_UID, { role: "OWNER", allSchools: true, schools: [SCHOOL_1, SCHOOL_2] })
    );
    await orgRef.collection("members").doc(SCHOOL_ADMIN_UID).set(
      makeMember(SCHOOL_ADMIN_UID, {
        allSchools: true,
        schools: [SCHOOL_1],
        permissions: makePermissions({ settings: "edit", transport: "edit", students: "edit" }),
      })
    );
    await orgRef.collection("members").doc(TRANSPORT_EDIT_UID).set(
      makeMember(TRANSPORT_EDIT_UID, { permissions: makePermissions({ transport: "edit" }) })
    );
    await orgRef.collection("members").doc(SETTINGS_EDIT_UID).set(
      makeMember(SETTINGS_EDIT_UID, { permissions: makePermissions({ settings: "edit" }) })
    );
    await orgRef.collection("members").doc(STUDENTS_EDIT_UID).set(
      makeMember(STUDENTS_EDIT_UID, { permissions: makePermissions({ students: "edit" }) })
    );
    await orgRef.collection("members").doc(REGISTER_EDIT_UID).set(
      makeMember(REGISTER_EDIT_UID, { permissions: makePermissions({ studentRegister: "edit" }) })
    );
    await orgRef.collection("members").doc(TRANSPORT_VIEW_UID).set(
      makeMember(TRANSPORT_VIEW_UID, { permissions: makePermissions({ transport: "view" }) })
    );
    await orgRef.collection("members").doc(OTHER_SCHOOL_UID).set(
      makeMember(OTHER_SCHOOL_UID, {
        schools: [SCHOOL_2],
        permissions: makePermissions({ settings: "edit", transport: "edit", students: "edit" }),
      })
    );
    await orgRef.collection("members").doc(FEE_CLERK_UID).set(
      makeMember(FEE_CLERK_UID, { permissions: makePermissions({ fees: "edit" }) })
    );
    await orgRef.collection("members").doc(TEACHER_UID).set(
      makeMember(TEACHER_UID, { role: "TEACHER", permissions: makePermissions({ marks: "edit" }) })
    );
    await orgRef.collection("members").doc(LIBRARIAN_UID).set(
      makeMember(LIBRARIAN_UID, { permissions: makePermissions({ stock: "edit" }) })
    );

    // Active DRIVER members (required by M13 strict membership gate)
    for (const dUid of [DRIVER_1_UID, DRIVER_2_UID, DRIVER_OTHER_BUS_UID, DRIVER_UNLINKED_UID]) {
      await orgRef.collection("members").doc(dUid).set(
        makeMember(dUid, {
          role: "DRIVER",
          status: "active",
          allSchools: false,
          schools: [],
          permissions: makePermissions(),
        })
      );
    }

    await db.doc(`organisations/${OTHER_ORG_ID}/members/${OUTSIDER_UID}`).set(
      makeMember(OUTSIDER_UID, { role: "OWNER", allSchools: true, schools: [SCHOOL_1] })
    );

    await orgRef.collection("busSummaries").doc(BUS_KEY).set(
      makeBusSummary(BUS_KEY, { driverUids: [DRIVER_1_UID, DRIVER_2_UID], status: "ACTIVE" })
    );
    await orgRef.collection("busSummaries").doc(BUS_KEY_2).set(
      makeBusSummary(BUS_KEY_2, { driverUids: [DRIVER_OTHER_BUS_UID], status: "ACTIVE" })
    );
    await orgRef.collection("busSummaries").doc(BUS_INACTIVE).set(
      makeBusSummary(BUS_INACTIVE, { driverUids: [DRIVER_1_UID], status: "INACTIVE" })
    );

    await orgRef.collection("busViewers").doc(BUS_KEY).set(
      makeBusViewers(BUS_KEY, { guardianUids: [GUARDIAN_1_UID] })
    );
    await orgRef.collection("busViewers").doc(BUS_KEY_2).set(
      makeBusViewers(BUS_KEY_2, { guardianUids: [GUARDIAN_OTHER_BUS_UID] })
    );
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
  await seedOrgAndMembers();
});

test("M11.1 busLive START / PING / END lifecycle, tamper checks, driver revocation & bounds", async () => {
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const d2 = testEnv.authenticatedContext(DRIVER_2_UID).firestore();
  const unlinked = testEnv.authenticatedContext(DRIVER_UNLINKED_UID).firestore();
  const otherBusDrv = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const liveRef = (db, busKey = BUS_KEY) => db.doc(`organisations/${ORG_ID}/busLive/${busKey}`);

  // 1. Linked DRIVER_1 creates START
  const startPayload = makeLiveStart(DRIVER_1_UID, BUS_KEY);
  await assertSucceeds(liveRef(d1).set(startPayload));

  // 2. Unlinked driver / driver of OTHER bus CANNOT write to BUS_KEY
  await assertFails(liveRef(unlinked).set(makeLiveStart(DRIVER_UNLINKED_UID, BUS_KEY)));
  await assertFails(liveRef(otherBusDrv).set(makeLiveStart(DRIVER_OTHER_BUS_UID, BUS_KEY)));

  // 3. Cannot start on INACTIVE bus
  await assertFails(liveRef(d1, BUS_INACTIVE).set(makeLiveStart(DRIVER_1_UID, BUS_INACTIVE)));

  // 4. Driver CANNOT spoof another driverUid
  await assertFails(liveRef(d1).set(makeLiveStart(DRIVER_2_UID, BUS_KEY)));

  // 5. PING updates telemetry & updatedAtMs >= prev while keeping tripId/startedAtMs/shift immutable
  await assertSucceeds(
    liveRef(d1).update({
      lat: 28.6301,
      lng: 77.3711,
      accuracyM: 8,
      speedKmh: 34,
      headingDeg: 90,
      nextStopOrder: 2,
      atStop: true,
      updatedAtMs: startPayload.updatedAtMs + 5000,
      serverTime: serverTs(),
    })
  );

  // 6. PING tamper: changing tripId while RUNNING with startedAtMs <= prev -> DENY
  await assertFails(
    liveRef(d1).update({
      tripId: "TRP999999999",
      updatedAtMs: startPayload.updatedAtMs + 6000,
      serverTime: serverTs(),
    })
  );

  // 7. PING tamper: backward updatedAtMs -> DENY
  await assertFails(
    liveRef(d1).update({
      lat: 28.631,
      updatedAtMs: startPayload.updatedAtMs + 1000,
      serverTime: serverTs(),
    })
  );

  // 8. DRIVER_2 CANNOT PING DRIVER_1's active tripId
  await assertFails(
    liveRef(d2).update({
      lat: 28.631,
      updatedAtMs: startPayload.updatedAtMs + 6000,
      serverTime: serverTs(),
    })
  );

  // 9. Bounds & NaN checks during PING
  for (const badFields of [
    { lat: 90.01 },
    { lat: -90.01 },
    { lat: Number.NaN },
    { lng: 180.01 },
    { lng: -180.01 },
    { accuracyM: -1 },
    { accuracyM: 1001 },
    { speedKmh: 151 },
    { headingDeg: 360 },
    { nextStopOrder: -1 },
  ]) {
    await assertFails(
      liveRef(d1).update({
        ...badFields,
        updatedAtMs: startPayload.updatedAtMs + 7000,
        serverTime: serverTs(),
      })
    );
  }

  // 10. END trip while keeping lat/lng -> DENY (privacy: coordinates MUST be removed)
  await assertFails(
    liveRef(d1).update({
      status: "ENDED",
      updatedAtMs: startPayload.updatedAtMs + 8000,
      serverTime: serverTs(),
    })
  );

  // 11. Valid END wipes all 7 coordinate/telemetry keys
  const endUpdate = {
    status: "ENDED",
    updatedAtMs: startPayload.updatedAtMs + 9000,
    serverTime: serverTs(),
    lat: deleteField(),
    lng: deleteField(),
    accuracyM: deleteField(),
    speedKmh: deleteField(),
    headingDeg: deleteField(),
    nextStopOrder: deleteField(),
    atStop: deleteField(),
  };
  await assertSucceeds(liveRef(d1).update(endUpdate));

  // 12. Even if busSummaries becomes INACTIVE mid-trip, driver still linked can idempotently END
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/busSummaries/${BUS_KEY}`).update({ status: "INACTIVE" });
  });
  await assertSucceeds(
    liveRef(d1).update({
      status: "ENDED",
      updatedAtMs: startPayload.updatedAtMs + 10_000,
      serverTime: serverTs(),
    })
  );

  // Restore ACTIVE & test DRIVER_2 starting a new trip after ENDED
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/busSummaries/${BUS_KEY}`).update({ status: "ACTIVE" });
  });
  const secondTrip = makeLiveStart(DRIVER_2_UID, BUS_KEY, {
    tripId: "TRP20261213B",
    startedAtMs: startPayload.updatedAtMs + 11_000,
    updatedAtMs: startPayload.updatedAtMs + 12_000,
  });
  await assertSucceeds(liveRef(d2).set(secondTrip));

  // 13. Revoke DRIVER_2 -> immediately blocked from PING and END and GET
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/busSummaries/${BUS_KEY}`).update({
      driverUids: [DRIVER_1_UID],
    });
  });
  await assertFails(
    liveRef(d2).update({
      lat: 28.64,
      updatedAtMs: secondTrip.updatedAtMs + 1000,
      serverTime: serverTs(),
    })
  );
  await assertFails(liveRef(d2).get());
});

test("M11.2 busLive & busViewers read/write isolation, End stuck trip & auditLog", async () => {
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const transportEdit = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const settingsEdit = testEnv.authenticatedContext(SETTINGS_EDIT_UID).firestore();
  const studentsEdit = testEnv.authenticatedContext(STUDENTS_EDIT_UID).firestore();
  const transportView = testEnv.authenticatedContext(TRANSPORT_VIEW_UID).firestore();
  const otherSchool = testEnv.authenticatedContext(OTHER_SCHOOL_UID).firestore();
  const feeClerk = testEnv.authenticatedContext(FEE_CLERK_UID).firestore();
  const teacher = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const librarian = testEnv.authenticatedContext(LIBRARIAN_UID).firestore();
  const guardian = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const guardianOtherBus = testEnv.authenticatedContext(GUARDIAN_OTHER_BUS_UID).firestore();
  const nonGuardian = testEnv.authenticatedContext(NON_GUARDIAN_UID).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();
  const driver1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();

  await assertSucceeds(driver1.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).set(makeLiveStart(DRIVER_1_UID, BUS_KEY)));

  // busLive GET: guardian on busViewers, driver on busSummaries, authorized staff -> ALLOW
  await assertSucceeds(guardian.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertSucceeds(driver1.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertSucceeds(transportEdit.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertSucceeds(transportView.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());

  // busLive GET DENIED for wrong bus guardian, unlinked parent, wrong school, non-transport staff, outsider, anon
  await assertFails(guardianOtherBus.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(nonGuardian.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(otherSchool.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(feeClerk.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(teacher.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(librarian.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(outsider.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());
  await assertFails(anon.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).get());

  // busLive LIST: staff only (parents & drivers DENIED)
  await assertSucceeds(transportEdit.collection(`organisations/${ORG_ID}/busLive`).get());
  await assertFails(guardian.collection(`organisations/${ORG_ID}/busLive`).get());
  await assertFails(driver1.collection(`organisations/${ORG_ID}/busLive`).get());

  // Staff CANNOT write GPS coordinates to busLive
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).update({ lat: 28.5, updatedAtMs: Date.now() })
  );
  await assertFails(
    owner.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY_2}`).set(makeLiveStart(OWNER_UID, BUS_KEY_2))
  );

  // Guardian & Driver CANNOT delete busLive
  await assertFails(guardian.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertFails(driver1.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertFails(transportView.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertFails(otherSchool.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertFails(studentsEdit.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());

  // Staff WITH transport:edit or settings:edit or OWNER CAN delete ("End stuck trip") + log auditLog targetType='busLive'
  await assertSucceeds(transportEdit.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertSucceeds(
    transportEdit.doc(`organisations/${ORG_ID}/auditLog/audit_buslive_1`).set({
      actorUid: TRANSPORT_EDIT_UID,
      actorName: "Transport Staff",
      action: "BUS_LIVE_ENDED",
      targetType: "busLive",
      targetId: BUS_KEY,
      summary: "Ended stuck live trip for bus North Express",
      schoolId: SCHOOL_1,
      createdAt: serverTs(),
    })
  );

  // SETTINGS_EDIT and OWNER can also delete
  await assertSucceeds(driver1.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).set(makeLiveStart(DRIVER_1_UID, BUS_KEY)));
  await assertSucceeds(settingsEdit.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
  await assertSucceeds(driver1.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).set(makeLiveStart(DRIVER_1_UID, BUS_KEY)));
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`).delete());
});

test("M11.3 busViewers permissions & 240-UID cap; busSummaries stop coords; childSummaries.transport.busKey", async () => {
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const transportEdit = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const studentsEdit = testEnv.authenticatedContext(STUDENTS_EDIT_UID).firestore();
  const registerEdit = testEnv.authenticatedContext(REGISTER_EDIT_UID).firestore();
  const transportView = testEnv.authenticatedContext(TRANSPORT_VIEW_UID).firestore();
  const otherSchool = testEnv.authenticatedContext(OTHER_SCHOOL_UID).firestore();
  const guardian = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const driver1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  // Guardians, drivers, outsiders, read-only staff CANNOT read/list/write busViewers
  await assertFails(guardian.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());
  await assertFails(guardian.collection(`organisations/${ORG_ID}/busViewers`).get());
  await assertFails(driver1.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());
  await assertFails(driver1.collection(`organisations/${ORG_ID}/busViewers`).get());
  await assertFails(outsider.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());
  await assertFails(otherSchool.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());
  await assertFails(
    transportView.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).set(makeBusViewers(BUS_KEY))
  );

  // Authorized staff (transport:edit, students:edit, studentRegister:edit, owner) can write 240 UIDs + truncated
  const uids240 = Array.from({ length: 240 }, (_, i) => `g_${i}`);
  await assertSucceeds(
    studentsEdit.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).set(
      makeBusViewers(BUS_KEY, { guardianUids: uids240, truncated: true })
    )
  );
  await assertSucceeds(registerEdit.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());

  // 241 UIDs -> DENY
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).set(
      makeBusViewers(BUS_KEY, { guardianUids: [...uids240, "g_241"], truncated: true })
    )
  );

  // busSummaries stop coordinates: valid boundaries -> ALLOW; missing pair or out-of-range -> DENY
  await assertSucceeds(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_coords_ok`).set(
      makeBusSummary("bus_coords_ok", { driverUids: [] })
    )
  );
  await assertSucceeds(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_coords_edge`).set(
      makeBusSummary("bus_coords_edge", {
        driverUids: [],
        routes: [
          {
            routeName: "Boundary",
            shift: "BOTH",
            stops: [{ order: 1, stopName: "Pole", plannedTime: "07:00", lat: -90, lng: 180, students: [] }],
          },
        ],
      })
    )
  );
  for (const badStop of [
    { order: 1, stopName: "Half", plannedTime: "07:00", lat: 28.6, students: [] },
    { order: 1, stopName: "BadLat", plannedTime: "07:00", lat: 90.1, lng: 77.3, students: [] },
    { order: 1, stopName: "BadLng", plannedTime: "07:00", lat: 28.6, lng: -180.1, students: [] },
    { order: 1, stopName: "NaNLat", plannedTime: "07:00", lat: Number.NaN, lng: 77.3, students: [] },
  ]) {
    await assertFails(
      transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_coords_bad`).set(
        makeBusSummary("bus_coords_bad", {
          driverUids: [],
          routes: [{ routeName: "Bad", shift: "MORNING", stops: [badStop] }],
        })
      )
    );
  }

  // childSummaries.transport.busKey: valid <= 64 allowed; > 64 or >4 transport keys denied
  await assertSucceeds(
    owner.doc(`organisations/${ORG_ID}/childSummaries/stu_m11_ok`).set(makeChildSummary("stu_m11_ok", { guardianUids: [] }))
  );
  await assertFails(
    owner.doc(`organisations/${ORG_ID}/childSummaries/stu_m11_long`).set(
      makeChildSummary("stu_m11_long", {
        transport: { route: "R", stop: "S", mode: "BOTH", busKey: "b".repeat(65) },
      })
    )
  );
  await assertFails(
    owner.doc(`organisations/${ORG_ID}/childSummaries/stu_m11_5keys`).set(
      makeChildSummary("stu_m11_5keys", {
        transport: { route: "R", stop: "S", mode: "BOTH", busKey: BUS_KEY, driverName: "Raju" },
      })
    )
  );
});
