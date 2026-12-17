/**
 * TASK M12 — Transport Boarding Marks (`childBusStatus`), Trip History (`busTrips`),
 * and `busSummaries.childKeys` Firestore Rules Emulator Test Suite.
 *
 * Run via:
 *   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.busboarding.test.js"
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

const ORG_ID = "org_m12_boarding";
const OTHER_ORG_ID = "org_m12_other";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";

const BUS_KEY = "bus_north_01";
const BUS_KEY_2 = "bus_south_02";
const BUS_INACTIVE = "bus_inactive_03";
const BUS_LEGACY_NO_CHILDKEYS = "bus_legacy_04";

const CHILD_1 = "stu_child_01";
const CHILD_2 = "stu_child_02";
const CHILD_OTHER_BUS = "stu_other_bus";

const OWNER_UID = "uid_m12_owner";
const TRANSPORT_EDIT_UID = "uid_m12_transport_edit";
const TRANSPORT_VIEW_UID = "uid_m12_transport_view";
const SETTINGS_EDIT_UID = "uid_m12_settings_edit";
const OTHER_SCHOOL_UID = "uid_m12_other_school";
const FEE_CLERK_UID = "uid_m12_fee_clerk";
const TEACHER_UID = "uid_m12_teacher";
const LIBRARIAN_UID = "uid_m12_librarian";

const DRIVER_1_UID = "uid_m12_driver_1";
const DRIVER_2_UID = "uid_m12_driver_2";
const DRIVER_OTHER_BUS_UID = "uid_m12_driver_other_bus";
const DRIVER_INACTIVE_MEMBER_UID = "uid_m12_driver_inactive_mem";
const DRIVER_UNLINKED_UID = "uid_m12_driver_unlinked";

const GUARDIAN_1_UID = "uid_m12_guardian_1";
const GUARDIAN_2_UID = "uid_m12_guardian_2";
const NON_GUARDIAN_UID = "uid_m12_non_guardian";
const OUTSIDER_UID = "uid_m12_outsider";

const DAY_MS = 86_400_000;
const EIGHT_DAYS_MS = 8 * DAY_MS;

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function makePermissions(overrides = {}, fallback = "none") {
  const perms = {};
  for (const m of ALL_MODULES) perms[m] = fallback;
  return { ...perms, ...overrides };
}

function pastTs(msAgo = 5000) {
  return firebaseCompat.firestore.Timestamp.fromMillis(Date.now() - msAgo);
}

function serverTs() {
  return firebaseCompat.firestore.FieldValue.serverTimestamp();
}

function istDateIso(offsetDays = 0) {
  const istMs = Date.now() + 330 * 60_000 + offsetDays * DAY_MS;
  const d = new Date(istMs);
  const yyyy = d.getUTCFullYear();
  const mm = String(d.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(d.getUTCDate()).padStart(2, "0");
  return `${yyyy}-${mm}-${dd}`;
}

function compactDate(iso) {
  return iso.replace(/-/g, "");
}

function makeMember(uid, overrides = {}) {
  const ts = pastTs();
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9876543210",
    role: "OTHER",
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions: makePermissions(),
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
    schoolDisplayName: "Sunrise Public School",
    busKey,
    busName: `Bus ${busKey}`,
    busNumber: "UP16 AB 1234",
    driverUids: [],
    status: "ACTIVE",
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    childKeys: [CHILD_1, CHILD_2],
    routes: [
      {
        routeName: "Morning Route",
        shift: "MORNING",
        stops: [
          {
            order: 1,
            stopName: "Sector 62 Gate",
            plannedTime: "07:30",
            lat: 28.6279,
            lng: 77.3649,
            students: [
              { childKey: CHILD_1, childName: "Aarav", className: "5", section: "A", rollNo: 1, guardianCount: 1 },
            ],
          },
        ],
      },
    ],
    ...overrides,
  };
}

function makeChildSummary(childKey, guardianUids, overrides = {}) {
  const now = Date.now() - 2000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Sunrise Public School",
    childKey,
    childName: `Child ${childKey}`,
    className: "5",
    section: "A",
    rollNo: 1,
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids,
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "fedcba9876543210fedcba9876543210",
    truncated: false,
    transport: { route: "North", stop: "Gate", mode: "BOTH", busKey: BUS_KEY },
    ...overrides,
  };
}

function makeBoardingDoc(childKey, busKey, driverUid, overrides = {}) {
  const date = overrides.date || istDateIso(0);
  const now = Date.now() - 500;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    childKey,
    busKey,
    date,
    shift: "MORNING",
    tripId: "TRP20261213A",
    driverUid,
    status: "BOARDED",
    boardedAtMs: now - 1000,
    boardedStopOrder: 1,
    updatedAtMs: now,
    serverTime: serverTs(),
    expireAtMs: now + EIGHT_DAYS_MS,
    ...overrides,
  };
}

function makeBusTripDoc(busKey, tripId, driverUid, overrides = {}) {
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
    distanceKm: 12.4,
    pingsSent: 145,
    stopsReached: [
      { order: 1, arrivedAtMs: startedAtMs + 120_000, departedAtMs: startedAtMs + 180_000 },
      { order: 2, arrivedAtMs: startedAtMs + 600_000 },
    ],
    boardedCount: 18,
    droppedCount: 18,
    absentCount: 2,
    expireAtMs: endedAtMs + EIGHT_DAYS_MS,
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
      name: "Sunrise Public School",
      code: "sunrise-m12",
      ownerUid: OWNER_UID,
      contactMobile: "9876543210",
      contactEmail: "owner@school.test",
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

    await orgRef.collection("members").doc(OWNER_UID).set(
      makeMember(OWNER_UID, { role: "OWNER", allSchools: true, permissions: makePermissions({}, "edit") })
    );
    await orgRef.collection("members").doc(TRANSPORT_EDIT_UID).set(
      makeMember(TRANSPORT_EDIT_UID, { permissions: makePermissions({ transport: "edit" }) })
    );
    await orgRef.collection("members").doc(TRANSPORT_VIEW_UID).set(
      makeMember(TRANSPORT_VIEW_UID, { permissions: makePermissions({ transport: "view" }) })
    );
    await orgRef.collection("members").doc(SETTINGS_EDIT_UID).set(
      makeMember(SETTINGS_EDIT_UID, { permissions: makePermissions({ settings: "edit" }) })
    );
    await orgRef.collection("members").doc(OTHER_SCHOOL_UID).set(
      makeMember(OTHER_SCHOOL_UID, {
        schools: [SCHOOL_2],
        permissions: makePermissions({ transport: "edit", settings: "edit" }),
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
    // Driver who also has an INACTIVE membership doc (must be denied!)
    await orgRef.collection("members").doc(DRIVER_INACTIVE_MEMBER_UID).set(
      makeMember(DRIVER_INACTIVE_MEMBER_UID, {
        role: "DRIVER",
        status: "inactive",
        allSchools: false,
        schools: [],
        permissions: makePermissions(),
      })
    );
    await db.doc(`organisations/${OTHER_ORG_ID}/members/${OUTSIDER_UID}`).set(
      makeMember(OUTSIDER_UID, { role: "OWNER", allSchools: true })
    );

    await orgRef.collection("busSummaries").doc(BUS_KEY).set(
      makeBusSummary(BUS_KEY, {
        driverUids: [DRIVER_1_UID, DRIVER_2_UID],
        status: "ACTIVE",
        childKeys: [CHILD_1, CHILD_2],
      })
    );
    await orgRef.collection("busSummaries").doc(BUS_KEY_2).set(
      makeBusSummary(BUS_KEY_2, {
        driverUids: [DRIVER_OTHER_BUS_UID, DRIVER_INACTIVE_MEMBER_UID],
        status: "ACTIVE",
        childKeys: [CHILD_OTHER_BUS],
      })
    );
    await orgRef.collection("busSummaries").doc(BUS_INACTIVE).set(
      makeBusSummary(BUS_INACTIVE, {
        driverUids: [DRIVER_1_UID],
        status: "INACTIVE",
        childKeys: [CHILD_1],
      })
    );
    const legacy = makeBusSummary(BUS_LEGACY_NO_CHILDKEYS, {
      driverUids: [DRIVER_1_UID],
      status: "ACTIVE",
    });
    delete legacy.childKeys;
    await orgRef.collection("busSummaries").doc(BUS_LEGACY_NO_CHILDKEYS).set(legacy);

    await orgRef.collection("childSummaries").doc(CHILD_1).set(makeChildSummary(CHILD_1, [GUARDIAN_1_UID]));
    await orgRef.collection("childSummaries").doc(CHILD_2).set(makeChildSummary(CHILD_2, [GUARDIAN_2_UID]));
    await orgRef.collection("childSummaries").doc(CHILD_OTHER_BUS).set(
      makeChildSummary(CHILD_OTHER_BUS, [GUARDIAN_2_UID], {
        transport: { route: "South", stop: "Park", mode: "BOTH", busKey: BUS_KEY_2 },
      })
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
  await seedBase();
});

test("M12.1 childBusStatus CREATE: eligible driver, ±1 IST day, childKeys fail-closed, bounds & bad payloads", async () => {
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const dOther = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const dInactiveMem = testEnv.authenticatedContext(DRIVER_INACTIVE_MEMBER_UID).firestore();
  const dUnlinked = testEnv.authenticatedContext(DRIVER_UNLINKED_UID).firestore();
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const guardian1 = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();

  const today = istDateIso(0);
  const yesterday = istDateIso(-1);
  const tomorrow = istDateIso(1);
  const twoDaysAgo = istDateIso(-2);
  const twoDaysAhead = istDateIso(2);

  const docRef = (db, childKey, iso) =>
    db.doc(`organisations/${ORG_ID}/childBusStatus/${childKey}_${compactDate(iso)}`);

  // Valid creates: BOARDED (today), ABSENT (yesterday), NOT_BOARDED (tomorrow)
  await assertSucceeds(docRef(d1, CHILD_1, today).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: today, status: "BOARDED" })));
  await assertSucceeds(docRef(d1, CHILD_1, yesterday).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: yesterday, status: "ABSENT" })));
  await assertSucceeds(docRef(d1, CHILD_2, tomorrow).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: tomorrow, status: "NOT_BOARDED" })));

  // Date out of ±1 IST day window -> DENY
  await assertFails(docRef(d1, CHILD_1, twoDaysAgo).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: twoDaysAgo })));
  await assertFails(docRef(d1, CHILD_1, twoDaysAhead).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: twoDaysAhead })));

  // Cannot CREATE directly as DROPPED -> DENY
  await assertFails(docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, status: "DROPPED" })));

  // Child NOT in busSummaries.childKeys -> DENY
  await assertFails(docRef(d1, CHILD_OTHER_BUS, today).set(makeBoardingDoc(CHILD_OTHER_BUS, BUS_KEY, DRIVER_1_UID, { date: today })));

  // Missing childKeys on busSummaries (legacy doc) -> FAIL CLOSED (DENY)
  await assertFails(docRef(d1, CHILD_1, tomorrow).set(makeBoardingDoc(CHILD_1, BUS_LEGACY_NO_CHILDKEYS, DRIVER_1_UID, { date: tomorrow })));

  // Inactive bus -> DENY
  await assertFails(docRef(d1, CHILD_1, tomorrow).set(makeBoardingDoc(CHILD_1, BUS_INACTIVE, DRIVER_1_UID, { date: tomorrow })));

  // Driver with INACTIVE org membership -> DENY
  await assertFails(
    docRef(dInactiveMem, CHILD_OTHER_BUS, today).set(makeBoardingDoc(CHILD_OTHER_BUS, BUS_KEY_2, DRIVER_INACTIVE_MEMBER_UID, { date: today }))
  );

  // Driver of OTHER bus / unlinked driver / staff / guardian -> DENY
  await assertFails(docRef(dOther, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_OTHER_BUS_UID, { date: today })));
  await assertFails(docRef(dUnlinked, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_UNLINKED_UID, { date: today })));
  await assertFails(docRef(owner, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, OWNER_UID, { date: today })));
  await assertFails(docRef(guardian1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, GUARDIAN_1_UID, { date: today })));

  // Spoofed driverUid -> DENY
  await assertFails(docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_2_UID, { date: today })));

  // docId mismatch (wrong date suffix or wrong childKey prefix) -> DENY
  await assertFails(
    d1.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_2}_${compactDate(yesterday)}`).set(
      makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today })
    )
  );
  await assertFails(
    d1.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_1}_${compactDate(today)}`).set(
      makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today })
    )
  );

  // Extra unknown key -> DENY
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, childName: "NoPII" }))
  );

  // Bad expireAtMs (<= updatedAtMs or > +10 days) -> DENY
  const now = Date.now();
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, updatedAtMs: now, expireAtMs: now }))
  );
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, updatedAtMs: now, expireAtMs: now + 11 * DAY_MS }))
  );

  // Non-server serverTime / bad shift / bad tripId length -> DENY
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, serverTime: pastTs(1000) }))
  );
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, shift: "BOTH" }))
  );
  await assertFails(
    docRef(d1, CHILD_2, today).set(makeBoardingDoc(CHILD_2, BUS_KEY, DRIVER_1_UID, { date: today, tripId: "SHORT" }))
  );
});

test("M12.2 childBusStatus UPDATE: full status transition matrix, immutability, revocation & 7-key allow-list", async () => {
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const d2 = testEnv.authenticatedContext(DRIVER_2_UID).firestore();
  const today = istDateIso(0);
  const ref = (db) => db.doc(`organisations/${ORG_ID}/childBusStatus/${CHILD_1}_${compactDate(today)}`);
  const baseNow = Date.now() - 1000;

  // Start as NOT_BOARDED
  await assertSucceeds(
    ref(d1).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: today, status: "NOT_BOARDED", updatedAtMs: baseNow }))
  );

  // NOT_BOARDED -> DROPPED FORBIDDEN
  await assertFails(ref(d1).update({ status: "DROPPED", droppedAtMs: baseNow + 100, droppedStopOrder: 3, updatedAtMs: baseNow + 100, serverTime: serverTs() }));

  // NOT_BOARDED -> ABSENT ALLOWED; ABSENT -> DROPPED FORBIDDEN; ABSENT -> NOT_BOARDED ALLOWED
  await assertSucceeds(ref(d1).update({ status: "ABSENT", updatedAtMs: baseNow + 200, serverTime: serverTs() }));
  await assertFails(ref(d1).update({ status: "DROPPED", droppedAtMs: baseNow + 250, updatedAtMs: baseNow + 250, serverTime: serverTs() }));
  await assertSucceeds(ref(d1).update({ status: "NOT_BOARDED", updatedAtMs: baseNow + 300, serverTime: serverTs() }));

  // NOT_BOARDED -> BOARDED ALLOWED
  await assertSucceeds(ref(d1).update({ status: "BOARDED", boardedAtMs: baseNow + 400, boardedStopOrder: 2, updatedAtMs: baseNow + 400, serverTime: serverTs() }));

  // same -> same (BOARDED -> BOARDED) ALLOWED
  await assertSucceeds(ref(d1).update({ status: "BOARDED", boardedStopOrder: 2, updatedAtMs: baseNow + 450, serverTime: serverTs() }));

  // BOARDED -> ABSENT -> BOARDED ALLOWED; BOARDED -> NOT_BOARDED -> BOARDED ALLOWED
  await assertSucceeds(ref(d1).update({ status: "ABSENT", updatedAtMs: baseNow + 500, serverTime: serverTs() }));
  await assertSucceeds(ref(d1).update({ status: "BOARDED", boardedAtMs: baseNow + 550, updatedAtMs: baseNow + 550, serverTime: serverTs() }));
  await assertSucceeds(ref(d1).update({ status: "NOT_BOARDED", updatedAtMs: baseNow + 600, serverTime: serverTs() }));
  await assertSucceeds(ref(d1).update({ status: "BOARDED", boardedAtMs: baseNow + 650, updatedAtMs: baseNow + 650, serverTime: serverTs() }));

  // BOARDED -> DROPPED ALLOWED
  await assertSucceeds(ref(d1).update({ status: "DROPPED", droppedAtMs: baseNow + 700, droppedStopOrder: 5, updatedAtMs: baseNow + 700, serverTime: serverTs() }));

  // DROPPED -> ABSENT and DROPPED -> NOT_BOARDED FORBIDDEN
  await assertFails(ref(d1).update({ status: "ABSENT", updatedAtMs: baseNow + 750, serverTime: serverTs() }));
  await assertFails(ref(d1).update({ status: "NOT_BOARDED", updatedAtMs: baseNow + 760, serverTime: serverTs() }));

  // DROPPED -> BOARDED (undo accidental drop) ALLOWED
  await assertSucceeds(ref(d1).update({ status: "BOARDED", updatedAtMs: baseNow + 800, serverTime: serverTs() }));

  // Immutable field tamper checks -> DENY
  for (const tamper of [
    { tripId: "TRP999999999" },
    { shift: "EVENING" },
    { driverUid: DRIVER_2_UID },
    { expireAtMs: baseNow + 9 * DAY_MS },
    { extraNote: "illegal" },
  ]) {
    await assertFails(ref(d1).update({ ...tamper, updatedAtMs: baseNow + 900, serverTime: serverTs() }));
  }

  // D7a: Linked crew (DRIVER_2 / HELPER) on the same active bus CAN co-update 7 mutable keys while driverUid stays immutable;
  // unlinked/other-bus crew remain DENIED, and revoked crew remain DENIED.
  await assertSucceeds(ref(d2).update({ status: "DROPPED", updatedAtMs: baseNow + 950, serverTime: serverTs() }));
  const dOther = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const dUnlinked = testEnv.authenticatedContext(DRIVER_UNLINKED_UID).firestore();
  await assertFails(ref(dOther).update({ status: "BOARDED", updatedAtMs: baseNow + 960, serverTime: serverTs() }));
  await assertFails(ref(dUnlinked).update({ status: "BOARDED", updatedAtMs: baseNow + 970, serverTime: serverTs() }));

  // Revoke DRIVER_1 -> immediately blocked from updating
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}/busSummaries/${BUS_KEY}`).update({ driverUids: [DRIVER_2_UID] });
  });
  await assertFails(ref(d1).update({ status: "DROPPED", updatedAtMs: baseNow + 1000, serverTime: serverTs() }));
});

test("M12.3 childBusStatus READ (guardian 1-get including missing doc, driver list, staff) & DELETE denied", async () => {
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const dOther = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const guardian1 = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const guardian2 = testEnv.authenticatedContext(GUARDIAN_2_UID).firestore();
  const nonGuardian = testEnv.authenticatedContext(NON_GUARDIAN_UID).firestore();
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const transportEdit = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const transportView = testEnv.authenticatedContext(TRANSPORT_VIEW_UID).firestore();
  const settingsEdit = testEnv.authenticatedContext(SETTINGS_EDIT_UID).firestore();
  const otherSchool = testEnv.authenticatedContext(OTHER_SCHOOL_UID).firestore();
  const feeClerk = testEnv.authenticatedContext(FEE_CLERK_UID).firestore();
  const teacher = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const librarian = testEnv.authenticatedContext(LIBRARIAN_UID).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();

  const today = istDateIso(0);
  const c1Id = `${CHILD_1}_${compactDate(today)}`;
  const c2Id = `${CHILD_2}_${compactDate(today)}`;

  // Before driver marks boarding: guardian of CHILD_1 can GET missing doc ("no document = waiting")!
  const missingSnap = await assertSucceeds(guardian1.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  assert.equal(missingSnap.exists, false);
  // Guardian of CHILD_2 CANNOT probe CHILD_1's missing doc!
  await assertFails(guardian2.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(nonGuardian.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());

  // Seed today's boarding doc for CHILD_1
  await assertSucceeds(
    d1.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: today }))
  );

  // GET allowed: own guardian, eligible driver, authorized school staff
  await assertSucceeds(guardian1.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertSucceeds(d1.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertSucceeds(transportEdit.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertSucceeds(transportView.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertSucceeds(settingsEdit.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());

  // GET denied: other child's guardian, non-guardian, other bus driver, other school staff, non-transport staff, outsider, anon
  await assertFails(guardian2.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(nonGuardian.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(dOther.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(otherSchool.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(feeClerk.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(teacher.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(librarian.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(outsider.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());
  await assertFails(anon.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).get());

  // LIST: eligible driver constrained by busKey -> ALLOW; unfiltered or wrong bus -> DENY
  const driverList = await assertSucceeds(
    d1.collection(`organisations/${ORG_ID}/childBusStatus`).where("busKey", "==", BUS_KEY).where("date", "==", today).get()
  );
  assert.equal(driverList.size, 1);
  await assertFails(d1.collection(`organisations/${ORG_ID}/childBusStatus`).get());
  await assertFails(d1.collection(`organisations/${ORG_ID}/childBusStatus`).where("busKey", "==", BUS_KEY_2).get());

  // LIST: staff (including erasure query by childKey) -> ALLOW
  await assertSucceeds(owner.collection(`organisations/${ORG_ID}/childBusStatus`).where("childKey", "==", CHILD_1).get());
  await assertSucceeds(transportView.collection(`organisations/${ORG_ID}/childBusStatus`).where("busKey", "==", BUS_KEY).get());

  // LIST: guardians (even filtered by own childKey!), non-transport staff, outsider, anon -> DENY
  await assertFails(guardian1.collection(`organisations/${ORG_ID}/childBusStatus`).where("childKey", "==", CHILD_1).get());
  await assertFails(guardian1.collection(`organisations/${ORG_ID}/childBusStatus`).get());
  await assertFails(feeClerk.collection(`organisations/${ORG_ID}/childBusStatus`).get());
  await assertFails(outsider.collection(`organisations/${ORG_ID}/childBusStatus`).get());
  await assertFails(anon.collection(`organisations/${ORG_ID}/childBusStatus`).get());

  // DELETE: nobody can delete standalone (including OWNER!)
  for (const db of [owner, transportEdit, settingsEdit, d1, guardian1, outsider, anon]) {
    await assertFails(db.doc(`organisations/${ORG_ID}/childBusStatus/${c1Id}`).delete());
  }

  // Missing doc probe on CHILD_2 by GUARDIAN_2 succeeds ("waiting")
  const c2Missing = await assertSucceeds(guardian2.doc(`organisations/${ORG_ID}/childBusStatus/${c2Id}`).get());
  assert.equal(c2Missing.exists, false);
});

test("M12.4 busTrips CREATE, idempotent serverTime-only UPDATE, no-coords invariant, READ isolation & DELETE denied", async () => {
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();
  const d2 = testEnv.authenticatedContext(DRIVER_2_UID).firestore();
  const dOther = testEnv.authenticatedContext(DRIVER_OTHER_BUS_UID).firestore();
  const dInactiveMem = testEnv.authenticatedContext(DRIVER_INACTIVE_MEMBER_UID).firestore();
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const transportEdit = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const transportView = testEnv.authenticatedContext(TRANSPORT_VIEW_UID).firestore();
  const otherSchool = testEnv.authenticatedContext(OTHER_SCHOOL_UID).firestore();
  const feeClerk = testEnv.authenticatedContext(FEE_CLERK_UID).firestore();
  const guardian1 = testEnv.authenticatedContext(GUARDIAN_1_UID).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();

  const tripId = "TRP20261213M";
  const docId = `${BUS_KEY}_${tripId}`;
  const tripRef = (db, id = docId) => db.doc(`organisations/${ORG_ID}/busTrips/${id}`);
  const validTrip = makeBusTripDoc(BUS_KEY, tripId, DRIVER_1_UID);

  // Valid CREATE by eligible driver -> ALLOW
  await assertSucceeds(tripRef(d1).set(validTrip));

  // Idempotent re-send (only serverTime changes) by SAME eligible driver -> ALLOW
  await assertSucceeds(tripRef(d1).set({ ...validTrip, serverTime: serverTs() }));
  await assertSucceeds(tripRef(d1).update({ serverTime: serverTs() }));

  // Modifying ANY non-serverTime field -> DENY
  for (const badUpdate of [
    { distanceKm: 13.0, serverTime: serverTs() },
    { pingsSent: 146, serverTime: serverTs() },
    { boardedCount: 19, serverTime: serverTs() },
    { endedBy: "RECOVERY", serverTime: serverTs() },
    { stopsReached: [], serverTime: serverTs() },
  ]) {
    await assertFails(tripRef(d1).update(badUpdate));
  }

  // Different driver (even on same bus) cannot re-send -> DENY
  await assertFails(tripRef(d2).update({ serverTime: serverTs() }));

  // Coords anywhere (top-level lat/lng/coords OR inside stopsReached[0] OR stopsReached[last]) -> DENY
  const badTripId = "TRP20261213B";
  await assertFails(
    tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { lat: 28.6, lng: 77.3 }))
  );
  await assertFails(
    tripRef(d1, `${BUS_KEY}_${badTripId}`).set(
      makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, {
        stopsReached: [{ order: 1, arrivedAtMs: Date.now() - 5000, lat: 28.6, lng: 77.3 }],
      })
    )
  );
  await assertFails(
    tripRef(d1, `${BUS_KEY}_${badTripId}`).set(
      makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, {
        stopsReached: [
          { order: 1, arrivedAtMs: Date.now() - 9000 },
          { order: 2, arrivedAtMs: Date.now() - 6000 },
          { order: 3, arrivedAtMs: Date.now() - 3000, lat: 28.6, lng: 77.3 },
        ],
      })
    )
  );

  // Bounds & docId & eligibility checks -> DENY
  const now = Date.now() - 1000;
  await assertFails(tripRef(d1, `${BUS_KEY}_WRONGTID0001`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID)));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { startedAtMs: now, endedAtMs: now - 1000 })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { distanceKm: 500.1 })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { distanceKm: Number.NaN })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { pingsSent: 5001 })));
  // D7a raised busTrips count cap 60 -> 120: 120 allowed, 121 denied
  await assertSucceeds(tripRef(d1, `${BUS_KEY}_TRPM12OK0120`).set(makeBusTripDoc(BUS_KEY, "TRPM12OK0120", DRIVER_1_UID, { boardedCount: 120 })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { boardedCount: 121 })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { endedBy: "CRON" })));
  await assertFails(tripRef(d1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_1_UID, { expireAtMs: now + 11 * DAY_MS })));
  await assertFails(tripRef(d1, `${BUS_INACTIVE}_${badTripId}`).set(makeBusTripDoc(BUS_INACTIVE, badTripId, DRIVER_1_UID)));
  await assertFails(tripRef(dInactiveMem, `${BUS_KEY_2}_${badTripId}`).set(makeBusTripDoc(BUS_KEY_2, badTripId, DRIVER_INACTIVE_MEMBER_UID)));
  await assertFails(tripRef(dOther, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, DRIVER_OTHER_BUS_UID)));
  await assertFails(tripRef(guardian1, `${BUS_KEY}_${badTripId}`).set(makeBusTripDoc(BUS_KEY, badTripId, GUARDIAN_1_UID)));

  // READ: eligible driver (get + busKey-constrained list) & transport/settings/owner staff -> ALLOW
  await assertSucceeds(tripRef(d1).get());
  await assertSucceeds(d1.collection(`organisations/${ORG_ID}/busTrips`).where("busKey", "==", BUS_KEY).get());
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/busTrips/${docId}`).get());
  await assertSucceeds(transportEdit.doc(`organisations/${ORG_ID}/busTrips/${docId}`).get());
  await assertSucceeds(transportView.collection(`organisations/${ORG_ID}/busTrips`).where("busKey", "==", BUS_KEY).get());

  // READ DENIED: parents, unfiltered driver list, other bus driver, other school staff, non-transport staff, outsider, anon
  await assertFails(tripRef(guardian1).get());
  await assertFails(guardian1.collection(`organisations/${ORG_ID}/busTrips`).where("busKey", "==", BUS_KEY).get());
  await assertFails(d1.collection(`organisations/${ORG_ID}/busTrips`).get());
  await assertFails(tripRef(dOther).get());
  await assertFails(tripRef(otherSchool).get());
  await assertFails(tripRef(feeClerk).get());
  await assertFails(tripRef(outsider).get());
  await assertFails(tripRef(anon).get());

  // DELETE DENIED standalone for everybody (including OWNER)
  for (const db of [owner, transportEdit, d1, guardian1, outsider, anon]) {
    await assertFails(tripRef(db).delete());
  }
});

test("M12.5 busSummaries.childKeys additive validation & org teardown deletes childBusStatus + busTrips", async () => {
  const transportEdit = testEnv.authenticatedContext(TRANSPORT_EDIT_UID).firestore();
  const owner = testEnv.authenticatedContext(OWNER_UID).firestore();
  const d1 = testEnv.authenticatedContext(DRIVER_1_UID).firestore();

  // D7a raised busSummaries.childKeys cap 60 -> 120: 120 childKeys ALLOW, 121 childKeys DENY
  const keys120 = Array.from({ length: 120 }, (_, i) => `stu_${String(i + 1).padStart(3, "0")}`);
  await assertSucceeds(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_120`).set(
      makeBusSummary("bus_ck_120", { childKeys: keys120, childKeysTruncated: true })
    )
  );

  // Legacy busSummary without childKeys -> STILL ALLOW
  const legacyOk = makeBusSummary("bus_ck_legacy");
  delete legacyOk.childKeys;
  await assertSucceeds(transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_legacy`).set(legacyOk));

  // 121 childKeys -> DENY
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_121`).set(
      makeBusSummary("bus_ck_121", { childKeys: [...keys120, "stu_121"], childKeysTruncated: true })
    )
  );

  // Overlong childKey (65 chars) or empty string or non-bool childKeysTruncated -> DENY
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_long`).set(
      makeBusSummary("bus_ck_long", { childKeys: ["c".repeat(65)] })
    )
  );
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_empty`).set(
      makeBusSummary("bus_ck_empty", { childKeys: [""] })
    )
  );
  await assertFails(
    transportEdit.doc(`organisations/${ORG_ID}/busSummaries/bus_ck_badbool`).set(
      makeBusSummary("bus_ck_badbool", { childKeys: [CHILD_1], childKeysTruncated: "yes" })
    )
  );

  // Org teardown cleanup by OWNER: delete org root first, then delete childBusStatus & busTrips
  const today = istDateIso(0);
  const boardingId = `${CHILD_1}_${compactDate(today)}`;
  const tripId = "TRP20261213Z";
  const tripDocId = `${BUS_KEY}_${tripId}`;
  await assertSucceeds(d1.doc(`organisations/${ORG_ID}/childBusStatus/${boardingId}`).set(makeBoardingDoc(CHILD_1, BUS_KEY, DRIVER_1_UID, { date: today })));
  await assertSucceeds(d1.doc(`organisations/${ORG_ID}/busTrips/${tripDocId}`).set(makeBusTripDoc(BUS_KEY, tripId, DRIVER_1_UID)));

  await assertSucceeds(owner.doc(`organisations/${ORG_ID}`).delete());
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/childBusStatus/${boardingId}`).delete());
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/busTrips/${tripDocId}`).delete());
});
