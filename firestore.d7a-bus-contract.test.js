/**
 * TASK D7a — BUS CONTRACT v1.1 Emulator Test Suite.
 *
 * Verifies:
 *  1. Shift-aware `childBusStatus` IDs (`{childKey}_{yyyyMMdd}` legacy AND `{childKey}_{yyyyMMdd}_{M|E}` v1.1)
 *     including same-day MORNING + EVENING coexistence and strict shift-suffix matching.
 *  2. Guardian 1-get missing-doc ("Waiting") reads for both legacy and `_M`/`_E` IDs.
 *  3. Linked active `DRIVER` + `HELPER` crew co-marking (`create` sets immutable `driverUid`; linked
 *     crew on same `ACTIVE` bus may co-update 7 allowed keys; unlinked / other-bus / revoked denied;
 *     `HELPER` stays strictly isolated from non-transport data).
 *  4. 120-student bus roster cap on `busSummaries.childKeys` and `busTrips` count bounds (`120` allow, `121` deny).
 *  5. `busLive` optional `statusCode` (`RUNNING|DELAYED|BREAKDOWN|ARRIVED|ENDED`) & `statusNoteCode`
 *     (`TRAFFIC|TYRE|ENGINE|OTHER`) validation, transitions, and `ENDED` cleanup while keeping
 *     guardian `busViewers` isolation and v1 backward compatibility.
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

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_d7a_v11";
const SCHOOL_1 = "sch_1";
const BUS_KEY = "bus_jumbo_1";
const BUS_OTHER = "bus_other_2";
const CHILD_1 = "stu_001";
const CHILD_2 = "stu_002";

const OWNER_UID = "uid_d7a_owner";
const TRANSPORT_EDIT_UID = "uid_d7a_staff";
const DRIVER_UID = "uid_d7a_driver";
const HELPER_UID = "uid_d7a_helper";
const OTHER_HELPER_UID = "uid_d7a_other_helper";
const UNLINKED_HELPER_UID = "uid_d7a_unlinked_helper";
const GUARDIAN_1_UID = "uid_d7a_guardian_1";
const GUARDIAN_2_UID = "uid_d7a_guardian_2";

const DAY_MS = 86_400_000;
const EIGHT_DAYS_MS = 8 * DAY_MS;

const serverTs = () => firebaseCompat.firestore.FieldValue.serverTimestamp();
const delField = () => firebaseCompat.firestore.FieldValue.delete();

function pastTs(msAgo = 5000) {
  return firebaseCompat.firestore.Timestamp.fromMillis(Date.now() - msAgo);
}

function istDateIso(offsetDays = 0) {
  const d = new Date(Date.now() + 330 * 60_000 + offsetDays * DAY_MS);
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}-${String(d.getUTCDate()).padStart(2, "0")}`;
}

function compactDate(iso) {
  return iso.replace(/-/g, "");
}

function makeMember(uid, role = "HELPER", overrides = {}) {
  const ts = pastTs();
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9876543210",
    role,
    status: "active",
    allSchools: false,
    schools: role === "OWNER" ? [SCHOOL_1] : role === "OTHER" ? [SCHOOL_1] : [],
    permissions: { transport: role === "OWNER" || overrides._staff ? "edit" : "none", settings: "none" },
    teacherProfileCompleted: false,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    customRoleName: "",
    savedRoleId: "",
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeBusSummary(busKey, overrides = {}) {
  const now = Date.now() - 2000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Vidya Mandir",
    busKey,
    busName: `Bus ${busKey}`,
    busNumber: "UP32 D7 0001",
    driverUids: [DRIVER_UID, HELPER_UID],
    status: "ACTIVE",
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    childKeys: [CHILD_1, CHILD_2],
    routes: [
      {
        routeName: "Main Route",
        shift: "MORNING",
        stops: [
          {
            order: 1,
            stopName: "Main Chowk",
            plannedTime: "07:20",
            lat: 26.8467,
            lng: 80.9462,
            students: [{ childKey: CHILD_1, childName: "Aarav", className: "5", section: "A", rollNo: 1, guardianCount: 1 }],
          },
        ],
      },
    ],
    ...overrides,
  };
}

function makeBoarding(childKey, driverUid, overrides = {}) {
  const date = overrides.date || istDateIso(0);
  const now = Date.now() - 500;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    childKey,
    busKey: BUS_KEY,
    date,
    shift: "MORNING",
    tripId: "TRPD7ABRD001",
    driverUid,
    status: "BOARDED",
    boardedAtMs: now - 200,
    boardedStopOrder: 1,
    updatedAtMs: now,
    serverTime: serverTs(),
    expireAtMs: now + EIGHT_DAYS_MS,
    ...overrides,
  };
}

function makeTrip(tripId, driverUid, overrides = {}) {
  const now = Date.now() - 1000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey: BUS_KEY,
    tripId,
    driverUid,
    shift: "MORNING",
    date: istDateIso(0),
    startedAtMs: now - 1_800_000,
    endedAtMs: now,
    endedBy: "DRIVER",
    distanceKm: 18.2,
    pingsSent: 110,
    stopsReached: [{ order: 1, arrivedAtMs: now - 1_200_000, departedAtMs: now - 1_140_000 }],
    boardedCount: 25,
    droppedCount: 25,
    absentCount: 3,
    expireAtMs: now + EIGHT_DAYS_MS,
    serverTime: serverTs(),
    ...overrides,
  };
}

let testEnv;

async function seedBase() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastTs();
    const orgRef = db.collection("organisations").doc(ORG_ID);
    await orgRef.set({
      name: "Vidya Mandir",
      code: "vidya_d7a",
      ownerUid: OWNER_UID,
      contactMobile: "9876543210",
      contactEmail: "owner@vidya.test",
      settings: {
        currentSession: "2026-27",
        sessionsCsv: "2026-27",
        passPercent: 33,
        showPhotoAndAdmOnAnnual: true,
        showClassRank: false,
        lastBackupEpochMs: Date.now(),
      },
      createdAt: ts,
      updatedAt: ts,
    });

    await orgRef.collection("members").doc(OWNER_UID).set(makeMember(OWNER_UID, "OWNER", { allSchools: true }));
    await orgRef.collection("members").doc(TRANSPORT_EDIT_UID).set(
      makeMember(TRANSPORT_EDIT_UID, "OTHER", { permissions: { transport: "edit" } })
    );
    await orgRef.collection("members").doc(DRIVER_UID).set(makeMember(DRIVER_UID, "DRIVER"));
    await orgRef.collection("members").doc(HELPER_UID).set(makeMember(HELPER_UID, "HELPER"));
    await orgRef.collection("members").doc(OTHER_HELPER_UID).set(makeMember(OTHER_HELPER_UID, "HELPER"));
    await orgRef.collection("members").doc(UNLINKED_HELPER_UID).set(makeMember(UNLINKED_HELPER_UID, "HELPER"));

    await orgRef.collection("busSummaries").doc(BUS_KEY).set(makeBusSummary(BUS_KEY));
    await orgRef.collection("busSummaries").doc(BUS_OTHER).set(
      makeBusSummary(BUS_OTHER, { driverUids: [OTHER_HELPER_UID], childKeys: [CHILD_2] })
    );
    await orgRef.collection("busViewers").doc(BUS_KEY).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      busKey: BUS_KEY,
      guardianUids: [GUARDIAN_1_UID],
      truncated: false,
      updatedAtMs: Date.now() - 1000,
    });
    await orgRef.collection("childSummaries").doc(CHILD_1).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      schoolId: SCHOOL_1,
      schoolDisplayName: "Vidya Mandir",
      childKey: CHILD_1,
      childName: "Aarav",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      readOnlyUntilMs: 0,
      guardianUids: [GUARDIAN_1_UID],
      updatedAtMs: Date.now() - 1000,
      publishedAtMs: Date.now() - 1000,
      summaryHash: "0123456789abcdef0123456789abcdef",
      truncated: false,
    });
    await orgRef.collection("childSummaries").doc(CHILD_2).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      schoolId: SCHOOL_1,
      schoolDisplayName: "Vidya Mandir",
      childKey: CHILD_2,
      childName: "Diya",
      className: "6",
      section: "B",
      rollNo: 2,
      status: "ACTIVE",
      readOnlyUntilMs: 0,
      guardianUids: [GUARDIAN_2_UID],
      updatedAtMs: Date.now() - 1000,
      publishedAtMs: Date.now() - 1000,
      summaryHash: "fedcba9876543210fedcba9876543210",
      truncated: false,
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
  await seedBase();
});

test("D7a.1 dual childBusStatus doc IDs allow same-day Morning + Evening coexistence and legacy compat", async () => {
  const driver = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const helper = testEnv.authenticatedContext(HELPER_UID).firestore();
  const g1 = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const g2 = testEnv.authenticatedContext(GUARDIAN_2_UID).firestore();

  const today = istDateIso(0);
  const compact = compactDate(today);
  const mRef = `organisations/${ORG_ID}/childBusStatus/${CHILD_1}_${compact}_M`;
  const eRef = `organisations/${ORG_ID}/childBusStatus/${CHILD_1}_${compact}_E`;
  const legacyRef = `organisations/${ORG_ID}/childBusStatus/${CHILD_2}_${compact}`;

  // Guardian 1 can read missing shift-aware docs ("Waiting") with 1 get; Guardian 2 & bad suffix denied
  const mWait = await assertSucceeds(g1.doc(mRef).get());
  const eWait = await assertSucceeds(g1.doc(eRef).get());
  assert.equal(mWait.exists, false);
  assert.equal(eWait.exists, false);
  await assertFails(g2.doc(mRef).get());
  await assertFails(g1.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_1}_${compact}_X`).get());

  // Driver marks Morning _M and Helper marks Evening _E for the SAME child on the SAME day
  await assertSucceeds(driver.doc(mRef).set(makeBoarding(CHILD_1, DRIVER_UID, { date: today, shift: "MORNING", tripId: "TRPD7AMORN01" })));
  await assertSucceeds(helper.doc(eRef).set(makeBoarding(CHILD_1, HELPER_UID, { date: today, shift: "EVENING", tripId: "TRPD7AEVEN01" })));

  // Legacy v1 ID continues to work during transition window
  await assertSucceeds(driver.doc(legacyRef).set(makeBoarding(CHILD_2, DRIVER_UID, { date: today, shift: "MORNING" })));

  // Suffix/shift mismatch rejected (_M with EVENING, _E with MORNING, or _X)
  await assertFails(
    driver.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_2}_${compact}_M`).set(
      makeBoarding(CHILD_2, DRIVER_UID, { date: today, shift: "EVENING" })
    )
  );
  await assertFails(
    helper.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_2}_${compact}_E`).set(
      makeBoarding(CHILD_2, HELPER_UID, { date: today, shift: "MORNING" })
    )
  );
  await assertFails(
    driver.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_2}_${compact}_X`).set(
      makeBoarding(CHILD_2, DRIVER_UID, { date: today, shift: "MORNING" })
    )
  );

  // Guardian 1 can read both existing _M and _E docs independently
  const mRead = await assertSucceeds(g1.doc(mRef).get());
  const eRead = await assertSucceeds(g1.doc(eRef).get());
  assert.equal(mRead.data().shift, "MORNING");
  assert.equal(eRead.data().shift, "EVENING");
});

test("D7a.2 helper co-marking: HELPER + DRIVER co-update on same bus while preserving immutable driverUid & org isolation", async () => {
  const driver = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const helper = testEnv.authenticatedContext(HELPER_UID).firestore();
  const otherHelper = testEnv.authenticatedContext(OTHER_HELPER_UID).firestore();
  const unlinkedHelper = testEnv.authenticatedContext(UNLINKED_HELPER_UID).firestore();

  const today = istDateIso(0);
  const compact = compactDate(today);
  const morningId = `${CHILD_1}_${compact}_M`;
  const eveningId = `${CHILD_1}_${compact}_E`;
  const now = Date.now();

  // Driver creates morning doc -> Helper co-updates to DROPPED -> driverUid remains DRIVER_UID
  await assertSucceeds(
    driver.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).set(
      makeBoarding(CHILD_1, DRIVER_UID, { date: today, shift: "MORNING" })
    )
  );
  await assertSucceeds(
    helper.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).update({
      status: "DROPPED",
      droppedAtMs: now,
      droppedStopOrder: 4,
      updatedAtMs: now,
      serverTime: serverTs(),
    })
  );
  // Attempting to overwrite driverUid or shift or tripId during co-update -> DENY
  await assertFails(
    helper.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).update({
      driverUid: HELPER_UID,
      updatedAtMs: now + 50,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    helper.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).update({
      shift: "EVENING",
      updatedAtMs: now + 60,
      serverTime: serverTs(),
    })
  );

  // Helper creates evening doc -> Driver co-updates to DROPPED -> driverUid remains HELPER_UID
  await assertSucceeds(
    helper.doc(`organisations/${ORG_ID}/childBusStatus/${eveningId}`).set(
      makeBoarding(CHILD_1, HELPER_UID, { date: today, shift: "EVENING" })
    )
  );
  await assertSucceeds(
    driver.doc(`organisations/${ORG_ID}/childBusStatus/${eveningId}`).update({
      status: "DROPPED",
      droppedAtMs: now + 100,
      droppedStopOrder: 1,
      updatedAtMs: now + 100,
      serverTime: serverTs(),
    })
  );

  // Unlinked helper or helper on another bus CANNOT create or co-update
  await assertFails(
    unlinkedHelper.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).update({
      status: "BOARDED",
      updatedAtMs: now + 150,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    otherHelper.doc(`organisations/${ORG_ID}/childBusStatus/${morningId}`).update({
      status: "BOARDED",
      updatedAtMs: now + 160,
      serverTime: serverTs(),
    })
  );

  // Helper remains strictly isolated from non-transport data
  await assertFails(helper.doc(`organisations/${ORG_ID}/childSummaries/${CHILD_1}`).get());
  await assertFails(helper.doc(`organisations/${ORG_ID}/busViewers/${BUS_KEY}`).get());
});

test("D7a.3 120-student bus roster cap on busSummaries.childKeys and busTrips counts", async () => {
  const staff = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const driver = testEnv.authenticatedContext(DRIVER_UID).firestore();

  const keys120 = Array.from({ length: 120 }, (_, i) => `stu_${String(i + 1).padStart(3, "0")}`);
  await assertSucceeds(
    staff.doc(`organisations/${ORG_ID}/busSummaries/${BUS_KEY}`).set(
      makeBusSummary(BUS_KEY, { childKeys: keys120, childKeysTruncated: false })
    )
  );
  await assertFails(
    staff.doc(`organisations/${ORG_ID}/busSummaries/bus_over_120`).set(
      makeBusSummary("bus_over_120", { childKeys: [...keys120, "stu_121"], childKeysTruncated: true })
    )
  );

  await assertSucceeds(
    driver.doc(`organisations/${ORG_ID}/busTrips/${BUS_KEY}_TRPD7A000120`).set(
      makeTrip("TRPD7A000120", DRIVER_UID, { boardedCount: 120, droppedCount: 115, absentCount: 5 })
    )
  );
  await assertFails(
    driver.doc(`organisations/${ORG_ID}/busTrips/${BUS_KEY}_TRPD7A000121`).set(
      makeTrip("TRPD7A000121", DRIVER_UID, { boardedCount: 121, droppedCount: 120, absentCount: 0 })
    )
  );
  await assertFails(
    driver.doc(`organisations/${ORG_ID}/busTrips/${BUS_KEY}_TRPD7A000122`).set(
      makeTrip("TRPD7A000122", DRIVER_UID, { boardedCount: 0, droppedCount: 0, absentCount: 121 })
    )
  );
});

test("D7a.4 busLive optional statusCode & statusNoteCode lifecycle and guardian isolation", async () => {
  const driver = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const guardian = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const nonViewerGuardian = testEnv.authenticatedContext(GUARDIAN_2_UID).firestore();
  const now = Date.now();
  const liveRef = (db) => db.doc(`organisations/${ORG_ID}/busLive/${BUS_KEY}`);

  // Start RUNNING with DELAYED + TRAFFIC
  await assertSucceeds(
    liveRef(driver).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      busKey: BUS_KEY,
      driverUid: DRIVER_UID,
      tripId: "TRPD7ASTAT01",
      shift: "MORNING",
      status: "RUNNING",
      statusCode: "DELAYED",
      statusNoteCode: "TRAFFIC",
      lat: 26.8467,
      lng: 80.9462,
      accuracyM: 12,
      startedAtMs: now - 1000,
      updatedAtMs: now,
      serverTime: serverTs(),
    })
  );

  // Guardians in busViewers can read statusCode/statusNoteCode; non-viewers are DENIED
  const gSnap = await assertSucceeds(liveRef(guardian).get());
  assert.equal(gSnap.data().statusCode, "DELAYED");
  assert.equal(gSnap.data().statusNoteCode, "TRAFFIC");
  await assertFails(liveRef(nonViewerGuardian).get());

  // Ping transition to BREAKDOWN + ENGINE -> ARRIVED (clear note) -> invalid enum rejected
  await assertSucceeds(
    liveRef(driver).update({
      statusCode: "BREAKDOWN",
      statusNoteCode: "ENGINE",
      updatedAtMs: now + 100,
      serverTime: serverTs(),
    })
  );
  await assertSucceeds(
    liveRef(driver).update({
      statusCode: "ARRIVED",
      statusNoteCode: delField(),
      updatedAtMs: now + 200,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    liveRef(driver).update({
      statusCode: "UNKNOWN",
      updatedAtMs: now + 250,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    liveRef(driver).update({
      statusNoteCode: "CALL_ME_9876543210",
      updatedAtMs: now + 260,
      serverTime: serverTs(),
    })
  );
  await assertFails(
    liveRef(driver).update({
      statusCode: "ENDED",
      updatedAtMs: now + 270,
      serverTime: serverTs(),
    })
  );

  // End trip with non-ENDED statusCode or retained statusNoteCode -> DENY
  await assertFails(
    liveRef(driver).update({
      status: "ENDED",
      statusCode: "DELAYED",
      updatedAtMs: now + 300,
      serverTime: serverTs(),
      lat: delField(),
      lng: delField(),
      accuracyM: delField(),
      statusNoteCode: delField(),
    })
  );
  await assertFails(
    liveRef(driver).update({
      status: "ENDED",
      statusCode: "ENDED",
      statusNoteCode: "OTHER",
      updatedAtMs: now + 310,
      serverTime: serverTs(),
      lat: delField(),
      lng: delField(),
      accuracyM: delField(),
    })
  );

  // Clean END with statusCode: 'ENDED' (11 keys, telemetry stripped) -> ALLOW
  await assertSucceeds(
    liveRef(driver).update({
      status: "ENDED",
      statusCode: "ENDED",
      updatedAtMs: now + 400,
      serverTime: serverTs(),
      lat: delField(),
      lng: delField(),
      accuracyM: delField(),
      statusNoteCode: delField(),
    })
  );

  // v1 legacy trip without statusCode/statusNoteCode remains 100% compatible
  await assertSucceeds(
    liveRef(driver).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      busKey: BUS_KEY,
      driverUid: DRIVER_UID,
      tripId: "TRPD7ASTAT02",
      shift: "EVENING",
      status: "RUNNING",
      lat: 26.847,
      lng: 80.947,
      accuracyM: 8,
      startedAtMs: now + 500,
      updatedAtMs: now + 500,
      serverTime: serverTs(),
    })
  );
  await assertSucceeds(
    liveRef(driver).update({
      status: "ENDED",
      updatedAtMs: now + 600,
      serverTime: serverTs(),
      lat: delField(),
      lng: delField(),
      accuracyM: delField(),
    })
  );
});
