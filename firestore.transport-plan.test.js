/**
 * TASK M14 — Security rules & contract tests for:
 *   - organisations/{orgId}/transportPlan/current
 *   - organisations/{orgId}/transportPlanRequests/current
 *   - organisations/{orgId}/busSummaries/{busKey} (8 optional transport plan fields)
 *   - organisations/{orgId}/schools/{schoolId}/transportRoutes/{routeId} (planPinned, createdAtMs)
 *   - appConfig/adsConfig (bus_slot_price_rs, van_slot_price_rs)
 *   - All 10 JSON contract fixtures in tests/fixtures/driver-link/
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

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_m14";
const SCHOOL_1 = "sch_1";
const BUS_1 = "bus_m14_1";
const BUS_LEGACY = "bus_m14_legacy";

const OWNER_UID = "m14_owner";
const TRANSPORT_EDIT_UID = "m14_transport_edit";
const TRANSPORT_VIEW_UID = "m14_transport_view";
const SETTINGS_VIEW_UID = "m14_settings_view";
const TEACHER_STUDENTS_UID = "m14_teacher_students";
const DRIVER_UID = "m14_driver";
const HELPER_UID = "m14_helper";
const REMOVED_OWNER_UID = "m14_removed";
const GUARDIAN_UID = "m14_guardian";
const OUTSIDER_UID = "m14_outsider";
const APP_OWNER_UID = "m14_app_owner";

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
    stock: "none",
    transport: "none",
    ...overrides,
  };
}

function makeMember(uid, role, permissions = makePerms(), overrides = {}) {
  const ts = new Date(Date.now() - 10_000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.example`,
    mobile: "9000000000",
    role,
    status: "active",
    allSchools: false,
    schools: [SCHOOL_1],
    permissions,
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

function makeValidRequest(overrides = {}) {
  const now = Date.now() - 2_000;
  return {
    schemaVersion: 1,
    requestedBusSlots: 2,
    requestedVanSlots: 1,
    months: 3,
    contactPhone: "+919876543210",
    note: "Call between 10am and 1pm",
    status: "requested",
    createdAtMs: now - 1_000,
    updatedAtMs: now,
    orgName: "Sunrise Public School",
    ownerName: "Principal Owner",
    ...overrides,
  };
}

function makeBaseBusSummary(busKey = BUS_1, overrides = {}) {
  const now = Date.now() - 2_000;
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Sunrise Public School",
    busKey,
    busName: "North Bus 1",
    busNumber: "UP32 AB 1001",
    driverUids: [DRIVER_UID],
    status: "ACTIVE",
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "a".repeat(64),
    truncated: false,
    routes: [
      {
        routeName: "North Route",
        shift: "BOTH",
        stops: [
          {
            order: 1,
            stopName: "Station Chowk",
            plannedTime: "07:30",
            students: [],
          },
        ],
      },
    ],
    childKeys: ["stu_1"],
    ...overrides,
  };
}

function makeRouteDoc(overrides = {}) {
  const ts = new Date(Date.now() - 10_000);
  return {
    schoolId: SCHOOL_1,
    routeName: "North Bus 1",
    vehicleNumber: "UP32 AB 1001",
    vehicleType: "Bus",
    seatCapacity: 40,
    monthlyFeeRs: 600,
    driverName: "Ramesh",
    driverPhone: "9876543210",
    stops: [{ stopId: "s1", stopName: "Station Chowk", pickupTime: "07:30", monthlyFeeRs: 600 }],
    active: true,
    updatedByUid: OWNER_UID,
    updatedByName: "Principal Owner",
    clientEditedAtMs: Date.now() - 2_000,
    updatedAt: ts,
    ...overrides,
  };
}

function loadFixture(name) {
  const p = path.join(__dirname, "tests", "fixtures", "driver-link", name);
  return JSON.parse(fs.readFileSync(p, "utf8"));
}

function dbFor(uid, extraClaims = {}) {
  if (!uid) return testEnv.unauthenticatedContext().firestore();
  return testEnv.authenticatedContext(uid, {
    email: extraClaims.email || `${uid}@school.example`,
    email_verified: true,
    ...extraClaims,
  }).firestore();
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
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  const ts = new Date(Date.now() - 20_000);
  const now = Date.now() - 5_000;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_ID}`).set({
      name: "Sunrise Public School",
      ownerUid: OWNER_UID,
      orgCode: "m14-sunrise",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).set({
      name: "Sunrise Academy",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(
      makeMember(OWNER_UID, "OWNER", makePerms({ transport: "edit", settings: "edit" }), { allSchools: true })
    );
    await db.doc(`organisations/${ORG_ID}/members/${TRANSPORT_EDIT_UID}`).set(
      makeMember(TRANSPORT_EDIT_UID, "OFFICE_OPERATOR", makePerms({ transport: "edit" }))
    );
    await db.doc(`organisations/${ORG_ID}/members/${TRANSPORT_VIEW_UID}`).set(
      makeMember(TRANSPORT_VIEW_UID, "OFFICE_OPERATOR", makePerms({ transport: "view" }))
    );
    await db.doc(`organisations/${ORG_ID}/members/${SETTINGS_VIEW_UID}`).set(
      makeMember(SETTINGS_VIEW_UID, "OFFICE_OPERATOR", makePerms({ settings: "view" }))
    );
    await db.doc(`organisations/${ORG_ID}/members/${TEACHER_STUDENTS_UID}`).set(
      makeMember(TEACHER_STUDENTS_UID, "TEACHER", makePerms({ students: "edit", attendance: "edit" }))
    );
    await db.doc(`organisations/${ORG_ID}/members/${DRIVER_UID}`).set(
      makeMember(DRIVER_UID, "DRIVER", makePerms(), { schools: [] })
    );
    await db.doc(`organisations/${ORG_ID}/members/${HELPER_UID}`).set(
      makeMember(HELPER_UID, "HELPER", makePerms(), { schools: [] })
    );
    await db.doc(`organisations/${ORG_ID}/members/${REMOVED_OWNER_UID}`).set(
      makeMember(REMOVED_OWNER_UID, "OWNER", makePerms({ transport: "edit" }), { status: "removed", allSchools: true })
    );
    await db.doc(`organisations/${ORG_ID}/members/${GUARDIAN_UID}`).set(
      makeMember(GUARDIAN_UID, "OTHER", makePerms(), { status: "active" })
    );
    await db.doc(`organisations/${ORG_ID}/childSummaries/stu_1`).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      childKey: "stu_1",
      schoolId: SCHOOL_1,
      schoolDisplayName: "Sunrise Academy",
      childName: "Aarav",
      className: "5",
      section: "A",
      rollNo: 1,
      status: "ACTIVE",
      readOnlyUntilMs: 0,
      guardianUids: [GUARDIAN_UID],
      updatedAtMs: now,
      publishedAtMs: now,
      summaryHash: "b".repeat(64),
      truncated: false,
      attendance: { monthIso: "2026-12", present: 10, absent: 0, leave: 0, recentDays: [] },
      fees: { totalDue: 0, nextDueDate: "", lastReceipts: [], pendingMonths: [] },
      results: [],
      notices: [],
      diary: [],
    });

    await db.doc(`organisations/${ORG_ID}/transportPlan/current`).set({
      schemaVersion: 1,
      busSlots: 1,
      vanSlots: 1,
      validUntilMs: now + 30 * 86_400_000,
      graceHours: 24,
      state: "ACTIVE",
      updatedAtMs: now,
      note: "Seeded by test",
      activatedBy: "vivekvishawkarma02@gmail.com",
    });
    await db.doc(`organisations/${ORG_ID}/transportPlan/other`).set({
      schemaVersion: 1,
      busSlots: 1,
      vanSlots: 0,
      validUntilMs: now + 30 * 86_400_000,
      graceHours: 24,
      state: "ACTIVE",
      updatedAtMs: now,
    });

    await db.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(
      makeBaseBusSummary(BUS_1)
    );
    await db.doc(`organisations/${ORG_ID}/transportRoutes/${BUS_1}`).set(
      makeRouteDoc({ planPinned: false, createdAtMs: now - 60_000 })
    );

    await db.doc("appConfig/adsConfig").set({
      globalEnabled: true,
      todayBannerEnabled: true,
      orgChooserBannerEnabled: true,
      schoolChooserBannerEnabled: true,
      studentListBannerEnabled: true,
      teacherListBannerEnabled: true,
      reportListBannerEnabled: true,
      timetableViewBannerEnabled: true,
      pdfCloseInterstitialEnabled: true,
      rewardedAdFreeEnabled: true,
      requireServerVerifiedRewards: true,
      planTrialDays: 7,
      aseemInternalCap: 2000,
      bus_slot_price_rs: 99,
      van_slot_price_rs: 59,
      updatedAt: ts,
      updatedByEmail: "vivekvishawkarma02@gmail.com",
    });
  });
});

// =============================================================================
// 1. transportPlan/current — Read-only to staff; client writes strictly denied
// =============================================================================

test("transportPlan: OWNER and transport/settings view/edit staff can get current; DRIVER, HELPER, unrelated staff, outsider, anon, wrong docId denied", async () => {
  await assertSucceeds(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertSucceeds(dbFor(TRANSPORT_EDIT_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertSucceeds(dbFor(TRANSPORT_VIEW_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertSucceeds(dbFor(SETTINGS_VIEW_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());

  await assertFails(dbFor(DRIVER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(HELPER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(TEACHER_STUDENTS_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(REMOVED_OWNER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(GUARDIAN_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(OUTSIDER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).get());
  await assertFails(dbFor(null).doc(`organisations/${ORG_ID}/transportPlan/current`).get());

  // Wrong docId and list blocked while org exists
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlan/other`).get());
  await assertFails(dbFor(OWNER_UID).collection(`organisations/${ORG_ID}/transportPlan`).get());
});

test("transportPlan: ALL client create, update, and delete denied (even OWNER and APP_OWNER) while org exists", async () => {
  const validPlan = {
    schemaVersion: 1,
    busSlots: 5,
    vanSlots: 2,
    validUntilMs: Date.now() + 30 * 86_400_000,
    graceHours: 24,
    state: "ACTIVE",
    updatedAtMs: Date.now(),
  };

  for (const [uid, claims] of [
    [OWNER_UID, {}],
    [TRANSPORT_EDIT_UID, {}],
    [DRIVER_UID, {}],
    [OUTSIDER_UID, {}],
    [APP_OWNER_UID, { email: "vivekvishawkarma02@gmail.com", appOwner: true }],
  ]) {
    await assertFails(dbFor(uid, claims).doc(`organisations/${ORG_ID}/transportPlan/current`).update({ busSlots: 9 }));
    await assertFails(dbFor(uid, claims).doc(`organisations/${ORG_ID}/transportPlan/current`).delete());
    await assertFails(dbFor(uid, claims).doc(`organisations/${ORG_ID}/transportPlan/current2`).set(validPlan));
  }
});

test("transportPlan & transportPlanRequests: OWNER can list and delete during org teardown when org doc is deleted", async () => {
  await assertSucceeds(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlanRequests/current`).set(makeValidRequest()));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`organisations/${ORG_ID}`).delete();
  });

  await assertSucceeds(dbFor(OWNER_UID).collection(`organisations/${ORG_ID}/transportPlan`).get());
  await assertSucceeds(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlan/current`).delete());
  await assertSucceeds(dbFor(OWNER_UID).collection(`organisations/${ORG_ID}/transportPlanRequests`).get());
  await assertSucceeds(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlanRequests/current`).delete());
});

// =============================================================================
// 2. transportPlanRequests/current — Owner-only create/update/delete + strict schema
// =============================================================================

test("transportPlanRequests: only active OWNER can get/create/update/delete current; everyone else denied", async () => {
  const pathCur = `organisations/${ORG_ID}/transportPlanRequests/current`;

  // Non-owner create denied
  await assertFails(dbFor(TRANSPORT_EDIT_UID).doc(pathCur).set(makeValidRequest()));
  await assertFails(dbFor(DRIVER_UID).doc(pathCur).set(makeValidRequest()));
  await assertFails(dbFor(HELPER_UID).doc(pathCur).set(makeValidRequest()));
  await assertFails(dbFor(REMOVED_OWNER_UID).doc(pathCur).set(makeValidRequest()));
  await assertFails(dbFor(OUTSIDER_UID).doc(pathCur).set(makeValidRequest()));
  await assertFails(dbFor(null).doc(pathCur).set(makeValidRequest()));

  // Wrong docId denied even for OWNER
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_ID}/transportPlanRequests/other`).set(makeValidRequest()));

  // OWNER create + get + update succeed
  await assertSucceeds(dbFor(OWNER_UID).doc(pathCur).set(makeValidRequest()));
  await assertSucceeds(dbFor(OWNER_UID).doc(pathCur).get());
  await assertSucceeds(dbFor(OWNER_UID).doc(pathCur).update({
    requestedBusSlots: 4,
    months: 12,
    updatedAtMs: Date.now(),
  }));

  // Non-owner read/update/delete/list denied
  await assertFails(dbFor(TRANSPORT_EDIT_UID).doc(pathCur).get());
  await assertFails(dbFor(DRIVER_UID).doc(pathCur).get());
  await assertFails(dbFor(GUARDIAN_UID).doc(pathCur).get());
  await assertFails(dbFor(TRANSPORT_EDIT_UID).doc(pathCur).update({ note: "hijack" }));
  await assertFails(dbFor(TRANSPORT_EDIT_UID).doc(pathCur).delete());
  await assertFails(dbFor(OWNER_UID).collection(`organisations/${ORG_ID}/transportPlanRequests`).get());

  // OWNER delete succeeds
  await assertSucceeds(dbFor(OWNER_UID).doc(pathCur).delete());
});

test("transportPlanRequests: rejects out-of-range slots, invalid months, bad status, bad phone, oversize note/names, bad timestamps, extra keys", async () => {
  const pathCur = `organisations/${ORG_ID}/transportPlanRequests/current`;
  const ownerDb = dbFor(OWNER_UID);

  const invalidCases = [
    makeValidRequest({ requestedBusSlots: 11 }),
    makeValidRequest({ requestedBusSlots: -1 }),
    makeValidRequest({ requestedVanSlots: 11 }),
    makeValidRequest({ requestedVanSlots: -1 }),
    makeValidRequest({ months: 2 }),
    makeValidRequest({ months: 24 }),
    makeValidRequest({ status: "approved" }),
    makeValidRequest({ contactPhone: "" }),
    makeValidRequest({ contactPhone: "abc123" }),
    makeValidRequest({ contactPhone: "987-654-3210" }),
    makeValidRequest({ contactPhone: `+${"9".repeat(20)}` }),
    makeValidRequest({ note: "x".repeat(201) }),
    makeValidRequest({ orgName: "x".repeat(121) }),
    makeValidRequest({ ownerName: "x".repeat(121) }),
    makeValidRequest({ schemaVersion: 2 }),
    makeValidRequest({ createdAtMs: 1_000, updatedAtMs: 2_000 }),
    makeValidRequest({ createdAtMs: Date.now(), updatedAtMs: Date.now() - 5_000 }),
    { ...makeValidRequest(), priceRs: 99 },
  ];

  for (const payload of invalidCases) {
    await assertFails(ownerDb.doc(pathCur).set(payload));
  }
});

// =============================================================================
// 3. busSummaries/{busKey} — 8 optional plan keys all-or-none + invariants
// =============================================================================

test("busSummaries: legacy docs (0 plan keys) and valid PAID/FREE/OVER_LIMIT succeed; partial or inconsistent plan keys fail", async () => {
  const staffDb = dbFor(TRANSPORT_EDIT_UID);
  const now = Date.now() - 2_000;
  const future = now + 30 * 86_400_000;

  // Legacy (0 of 8 plan keys) still allowed
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_LEGACY}`).set(
      makeBaseBusSummary(BUS_LEGACY, { driverUids: [] })
    )
  );

  // Valid PAID, FREE, OVER_LIMIT
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(
      makeBaseBusSummary(BUS_1, {
        vehicleClass: "BUS",
        planTier: "PAID",
        gpsAllowed: true,
        adsRequired: false,
        planValidUntilMs: future,
        planGraceUntilMs: future + 24 * 3_600_000,
        planMessageCode: "",
        planPublishedAtMs: now,
      })
    )
  );
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(
      makeBaseBusSummary(BUS_1, {
        vehicleClass: "VAN",
        planTier: "FREE",
        gpsAllowed: false,
        adsRequired: true,
        planValidUntilMs: 0,
        planGraceUntilMs: 0,
        planMessageCode: "",
        planPublishedAtMs: now,
      })
    )
  );
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(
      makeBaseBusSummary(BUS_1, {
        vehicleClass: "BUS",
        planTier: "OVER_LIMIT",
        gpsAllowed: false,
        adsRequired: true,
        planValidUntilMs: 0,
        planGraceUntilMs: 0,
        planMessageCode: "NOT_IN_PLAN",
        planPublishedAtMs: now,
      })
    )
  );
  await assertSucceeds(
    staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(
      makeBaseBusSummary(BUS_1, {
        vehicleClass: "BUS",
        planTier: "OVER_LIMIT",
        gpsAllowed: false,
        adsRequired: true,
        planValidUntilMs: 0,
        planGraceUntilMs: 0,
        planMessageCode: "PLAN_EXPIRED",
        planPublishedAtMs: now,
      })
    )
  );

  const invalidBusPayloads = [
    // Partial (1 of 8, 7 of 8)
    makeBaseBusSummary(BUS_1, { planTier: "FREE" }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "PAID",
      gpsAllowed: true,
      adsRequired: false,
      planValidUntilMs: future,
      planGraceUntilMs: future,
      planMessageCode: "",
      // missing planPublishedAtMs
    }),
    // PAID invariants broken
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "PAID",
      gpsAllowed: false,
      adsRequired: false,
      planValidUntilMs: future,
      planGraceUntilMs: future,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "PAID",
      gpsAllowed: true,
      adsRequired: true,
      planValidUntilMs: future,
      planGraceUntilMs: future,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "PAID",
      gpsAllowed: true,
      adsRequired: false,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "PAID",
      gpsAllowed: true,
      adsRequired: false,
      planValidUntilMs: future,
      planGraceUntilMs: future - 1,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    // FREE/OVER_LIMIT invariants broken
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "FREE",
      gpsAllowed: true,
      adsRequired: true,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "OVER_LIMIT",
      gpsAllowed: false,
      adsRequired: false,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "NOT_IN_PLAN",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "FREE",
      gpsAllowed: false,
      adsRequired: true,
      planValidUntilMs: future,
      planGraceUntilMs: future,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    // Bad enums & forbidden keys
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "AUTO",
      planTier: "FREE",
      gpsAllowed: false,
      adsRequired: true,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "TRIAL",
      gpsAllowed: false,
      adsRequired: true,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "FREE",
      gpsAllowed: false,
      adsRequired: true,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "OK",
      planPublishedAtMs: now,
    }),
    makeBaseBusSummary(BUS_1, {
      vehicleClass: "BUS",
      planTier: "FREE",
      gpsAllowed: false,
      adsRequired: true,
      planValidUntilMs: 0,
      planGraceUntilMs: 0,
      planMessageCode: "",
      planPublishedAtMs: now,
      priceRs: 99,
    }),
  ];

  for (const payload of invalidBusPayloads) {
    await assertFails(staffDb.doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).set(payload));
  }

  // Linked driver cannot tamper with plan fields
  await assertFails(
    dbFor(DRIVER_UID).doc(`organisations/${ORG_ID}/busSummaries/${BUS_1}`).update({
      planTier: "PAID",
      gpsAllowed: true,
      updatedAtMs: now + 500,
    })
  );
});

// =============================================================================
// 4. transportRoutes planPinned (Owner-only) & createdAtMs + appConfig prices
// =============================================================================

test("transportRoutes: planPinned can be set/modified ONLY by OWNER; transport:edit staff can edit routes when preserving planPinned", async () => {
  const routesCol = `organisations/${ORG_ID}/transportRoutes`;
  const ownerDb = dbFor(OWNER_UID);
  const staffDb = dbFor(TRANSPORT_EDIT_UID);

  // Non-owner cannot create with planPinned=true, CAN create with planPinned=false or omitted
  await assertFails(staffDb.doc(`${routesCol}/r_staff_bad`).set(makeRouteDoc({ planPinned: true, createdAtMs: Date.now() - 1000, updatedByUid: TRANSPORT_EDIT_UID })));
  await assertSucceeds(staffDb.doc(`${routesCol}/r_staff_ok`).set(makeRouteDoc({ planPinned: false, createdAtMs: Date.now() - 1000, updatedByUid: TRANSPORT_EDIT_UID, updatedAt: serverTs() })));

  // Non-owner cannot flip planPinned from false -> true, CAN edit monthlyFeeRs while keeping planPinned false
  await assertFails(staffDb.doc(`${routesCol}/${BUS_1}`).update({ planPinned: true, updatedByUid: TRANSPORT_EDIT_UID, clientEditedAtMs: Date.now(), updatedAt: serverTs() }));
  await assertSucceeds(staffDb.doc(`${routesCol}/${BUS_1}`).update({ monthlyFeeRs: 650, planPinned: false, updatedByUid: TRANSPORT_EDIT_UID, clientEditedAtMs: Date.now(), updatedAt: serverTs() }));

  // OWNER can create with planPinned=true and toggle planPinned on existing routes
  await assertSucceeds(ownerDb.doc(`${routesCol}/r_owner_pin`).set(makeRouteDoc({ planPinned: true, createdAtMs: Date.now() - 1000, updatedAt: serverTs() })));
  await assertSucceeds(ownerDb.doc(`${routesCol}/${BUS_1}`).update({ planPinned: true, updatedByUid: OWNER_UID, clientEditedAtMs: Date.now(), updatedAt: serverTs() }));
  await assertSucceeds(ownerDb.doc(`${routesCol}/${BUS_1}`).update({ planPinned: false, updatedByUid: OWNER_UID, clientEditedAtMs: Date.now(), updatedAt: serverTs() }));

  // Invalid createdAtMs fails
  await assertFails(ownerDb.doc(`${routesCol}/r_bad_created`).set(makeRouteDoc({ createdAtMs: -5, updatedAt: serverTs() })));
});

test("appConfig/adsConfig: APP_OWNER can update valid bus_slot_price_rs/van_slot_price_rs (1..9999); out-of-range or school owner denied", async () => {
  const appOwnerDb = dbFor(APP_OWNER_UID, { email: "vivekvishawkarma02@gmail.com", appOwner: true });
  const ownerDb = dbFor(OWNER_UID);

  await assertSucceeds(appOwnerDb.doc("appConfig/adsConfig").update({
    bus_slot_price_rs: 149,
    van_slot_price_rs: 79,
    updatedAt: serverTs(),
  }));

  await assertFails(appOwnerDb.doc("appConfig/adsConfig").update({ bus_slot_price_rs: 0 }));
  await assertFails(appOwnerDb.doc("appConfig/adsConfig").update({ van_slot_price_rs: 10000 }));
  await assertFails(ownerDb.doc("appConfig/adsConfig").update({ bus_slot_price_rs: 1 }));
});

// =============================================================================
// 5. All 10 JSON Contract Fixtures in tests/fixtures/driver-link/
// =============================================================================

test("fixtures: all 10 M14 JSON contract fixtures behave as expected under live Firestore rules", async () => {
  const staffDb = dbFor(TRANSPORT_EDIT_UID);
  const ownerDb = dbFor(OWNER_UID);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc("organisations/org_1").set({
      name: "Sunrise Public School",
      ownerUid: OWNER_UID,
      createdAt: new Date(Date.now() - 20_000),
      updatedAt: new Date(Date.now() - 20_000),
    });
    await db.doc(`organisations/org_1/members/${OWNER_UID}`).set(
      makeMember(OWNER_UID, "OWNER", makePerms({ transport: "edit", settings: "edit" }), { allSchools: true })
    );
    await db.doc(`organisations/org_1/members/${TRANSPORT_EDIT_UID}`).set(
      makeMember(TRANSPORT_EDIT_UID, "OFFICE_OPERATOR", makePerms({ transport: "edit" }), { allSchools: true })
    );
  });

  // busSummaries fixtures
  for (const validFile of ["busSummary_paid.json", "busSummary_free.json", "busSummary_over_limit.json"]) {
    const fx = loadFixture(validFile);
    await assertSucceeds(staffDb.doc(`organisations/${fx.orgId}/busSummaries/${fx.busKey}`).set(fx));
  }
  for (const invalidFile of ["busSummary_plan_invalid_paid_no_gps.json", "busSummary_plan_invalid_free_no_ads.json"]) {
    const fx = loadFixture(invalidFile);
    await assertFails(staffDb.doc(`organisations/${fx.orgId}/busSummaries/${fx.busKey}`).set(fx));
  }

  // transportPlan fixtures (clients never allowed to write transportPlan/current)
  const validPlan = loadFixture("transportPlan_valid.json");
  assert.equal(validPlan.schemaVersion, 1);
  assert.equal(validPlan.state, "ACTIVE");
  await assertFails(ownerDb.doc(`organisations/${ORG_ID}/transportPlan/current`).set(validPlan));
  const invalidPlan = loadFixture("transportPlan_invalid_slots.json");
  assert.equal(invalidPlan.busSlots > 10, true);
  await assertFails(ownerDb.doc(`organisations/${ORG_ID}/transportPlan/current`).set(invalidPlan));

  // transportPlanRequest fixtures
  const validReq = loadFixture("transportPlanRequest_valid.json");
  await assertSucceeds(ownerDb.doc(`organisations/${ORG_ID}/transportPlanRequests/current`).set(validReq));

  for (const badReqFile of ["transportPlanRequest_invalid_status.json", "transportPlanRequest_invalid_phone.json"]) {
    const badReq = loadFixture(badReqFile);
    await assertFails(ownerDb.doc(`organisations/${ORG_ID}/transportPlanRequests/current`).set(badReq));
  }
});
