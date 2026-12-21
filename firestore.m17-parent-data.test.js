/**
 * TASK M17 — Security rules & contract tests for Parent-facing data expansion:
 *   1. organisations/{orgId}/busRoutes/{busKey}
 *   2. organisations/{orgId}/childSummaries/{childKey}.transport (M17 additive stopId/order/shift/times)
 *   3. organisations/{orgId}/childSummaries/{childKey}.timetable (weekly class timetable, zero teacher PII)
 *   4. organisations/{orgId}/childSummaries/{childKey}.calendar (next <= 20 upcoming school calendar items)
 *   5. organisations/{orgId}/childSummaries/{childKey}.diary (cap raised from 20 to 60 entries)
 *   6. Worst-case M8+M9+M11+M17 payload CREATE & UPDATE across Owner, Librarian, Academic Manager, Teacher
 *      verifying runtime evaluation stays strictly under Firestore's 1,000-expression ceiling.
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

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_1 = "org_1";
const ORG_2 = "org_2";
const SCHOOL_1 = "sch_1";
const SCHOOL_2 = "sch_2";
const BUS_KEY = "bus_north_1";
const BUS_KEY_2 = "bus_south_2";
const CHILD_KEY = "stu_10";

const OWNER_UID = "owner_1";
const TRANSPORT_EDIT_UID = "staff_transport_edit";
const SETTINGS_EDIT_UID = "staff_settings_edit";
const TRANSPORT_VIEW_UID = "staff_transport_view";
const OTHER_SCHOOL_UID = "staff_other_school";
const LIBRARIAN_UID = "lib_1";
const ACADEMIC_MGR_UID = "acad_1";
const TEACHER_UID = "t_1";
const DRIVER_UID = "drv_1";
const HELPER_UID = "hlp_1";
const GUARDIAN_1_UID = "parent_1";
const GUARDIAN_UNLISTED_UID = "parent_unlisted";
const OTHER_ORG_GUARDIAN_UID = "parent_org2";
const OUTSIDER_UID = "outsider_1";

let testEnv;

function perms(overrides = {}) {
  return {
    students: "none",
    studentRegister: "none",
    marks: "none",
    fees: "none",
    attendance: "none",
    timetable: "none",
    teachers: "none",
    exams: "none",
    stock: "none",
    transport: "none",
    salary: "none",
    classDiary: "none",
    settings: "none",
    ...overrides,
  };
}

function memberDoc(uid, role, permissions, opts = {}) {
  return {
    uid,
    email: `${uid}@school.test`,
    name: uid,
    role,
    status: opts.status || "active",
    allSchools: opts.allSchools !== undefined ? opts.allSchools : true,
    allowedSchoolIds: opts.schools || [],
    permissions,
  };
}

function loadJson(relPath) {
  return JSON.parse(fs.readFileSync(path.join(__dirname, relPath), "utf8"));
}

function makeBusRoute(overrides = {}) {
  const base = loadJson("tests/fixtures/driver-link/busRoute_valid.json");
  return {
    ...base,
    updatedAtMs: Date.now() - 1000,
    ...overrides,
  };
}

function makeM17ChildSummary(overrides = {}) {
  const base = loadJson("tests/fixtures/parent-link/v1-rich-m17.json");
  const now = Date.now() - 1000;
  return {
    ...base,
    updatedAtMs: now,
    publishedAtMs: now,
    timetable: {
      ...base.timetable,
      updatedAtMs: now,
    },
    ...overrides,
  };
}

function makeWorstCaseM17Summary(childKey = "stu_worst_m17", overrides = {}) {
  const now = Date.now() - 1000;
  return {
    schemaVersion: 1,
    orgId: ORG_1,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Sunrise Public School",
    childKey,
    childName: "Aarav Sharma",
    className: "5th",
    section: "A",
    rollNo: 7,
    photoUrl: "https://cdn.school.example/photos/stu_worst.jpg",
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: [GUARDIAN_1_UID],
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "a".repeat(64),
    truncated: false,
    attendance: {
      monthIso: "2026-12",
      present: 20,
      absent: 1,
      leave: 1,
      recentDays: Array.from({ length: 31 }, (_, i) => ({
        date: `2026-12-${String(31 - i).padStart(2, "0")}`,
        status: "P",
      })),
    },
    fees: {
      totalDue: 2400,
      nextDueDate: "2027-01-15",
      lastReceipts: Array.from({ length: 10 }, (_, i) => ({
        receiptNo: `RCP-${i}`,
        date: "2026-12-01",
        amount: 1200,
        mode: "UPI",
      })),
      pendingMonths: ["Jan", "Feb", "Mar"],
      lateFinePaise: 5000,
      nextInstallmentDueDate: "2027-01-15",
      nextInstallmentAmountPaise: 120000,
      installments: Array.from({ length: 12 }, (_, i) => ({
        dueDate: `2026-${String(i + 1).padStart(2, "0")}-15`,
        amountPaise: 120000,
        paid: i < 8,
      })),
      policyNote: "Pay by 10th of each month.",
    },
    results: [
      {
        examTitle: "Half Yearly",
        totalObtained: 450,
        totalMax: 500,
        percent: 90,
        grade: "A+",
        status: "PASS",
        subjects: Array.from({ length: 12 }, (_, i) => ({
          name: `Subject ${i + 1}`,
          obtained: 85,
          max: 100,
        })),
      },
    ],
    notices: Array.from({ length: 10 }, (_, i) => ({
      id: `n_${i}`,
      date: "2026-12-10",
      title: `Notice ${i}`,
      shortBody: "School announcement body text.",
      pinned: i === 0,
    })),
    diary: Array.from({ length: 60 }, (_, i) => ({
      id: `d_${i}`,
      date: "2026-12-10",
      subject: "Maths",
      shortText: `HW: Exercise ${i + 1}`,
      kind: "HOMEWORK",
      dueDate: "2026-12-12",
    })),
    nextEvent: { date: "2026-12-25", title: "Christmas Holiday", kind: "HOLIDAY" },
    transport: {
      busName: "North Bus",
      busNumber: "UP32 AB 1234",
      stopName: "Station Chowk",
      busKey: BUS_KEY,
      stopId: "st_station_chowk",
      pickupOrder: 2,
      dropOrder: 3,
      shift: "BOTH",
      pickupTime: "07:20",
      dropTime: "14:40",
    },
    curriculum: Array.from({ length: 12 }, (_, i) => ({
      subject: `Subject ${i + 1}`,
      completedChapters: 6,
      totalChapters: 10,
      percentDone: 60,
      nextChapterTitle: `Chapter 7 of Subject ${i + 1}`,
      nextPlannedEnd: "2026-12-28",
    })),
    library: {
      openLoans: Array.from({ length: 5 }, (_, i) => ({
        title: `Book Title ${i + 1}`,
        dueDate: "2026-12-20",
        overdue: i === 0,
      })),
      openCount: 5,
      overdueCount: 1,
      pendingFinePaise: 500,
    },
    timetable: {
      updatedAtMs: now,
      days: Array.from({ length: 7 }, (_, d) => ({
        day: d + 1,
        periods: Array.from({ length: 10 }, (_, p) => ({
          n: p + 1,
          subject: `Subj ${p + 1}`,
          time: "08:00-08:40",
          ...(p === 3 ? { breakAfter: true } : {}),
        })),
      })),
    },
    calendar: Array.from({ length: 20 }, (_, i) => ({
      dateIso: `2027-01-${String((i % 28) + 1).padStart(2, "0")}`,
      ...(i % 4 === 0 ? { endDateIso: `2027-01-${String((i % 28) + 2).padStart(2, "0")}` } : {}),
      title: `School Event ${i + 1}`,
      kind: ["HOLIDAY", "EVENT", "EXAM", "PTM", "OTHER"][i % 5],
    })),
    ...overrides,
  };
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
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${ORG_1}`).set({
      name: "Sunrise Public School",
      ownerUid: OWNER_UID,
      orgCode: "SUN123",
    });
    await db.doc(`organisations/${ORG_2}`).set({
      name: "Other School",
      ownerUid: "owner_org2",
      orgCode: "OTH456",
    });
    const mCol = db.collection(`organisations/${ORG_1}/members`);
    await mCol.doc(OWNER_UID).set(memberDoc(OWNER_UID, "OWNER", perms({
      students: "edit", studentRegister: "edit", marks: "edit", fees: "edit", attendance: "edit",
      timetable: "edit", teachers: "edit", exams: "edit", stock: "edit", transport: "edit",
      salary: "edit", classDiary: "edit", settings: "edit",
    })));
    await mCol.doc(TRANSPORT_EDIT_UID).set(memberDoc(TRANSPORT_EDIT_UID, "OFFICE_OPERATOR", perms({ transport: "edit" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(SETTINGS_EDIT_UID).set(memberDoc(SETTINGS_EDIT_UID, "OFFICE_OPERATOR", perms({ settings: "edit" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(TRANSPORT_VIEW_UID).set(memberDoc(TRANSPORT_VIEW_UID, "OFFICE_OPERATOR", perms({ transport: "view" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(OTHER_SCHOOL_UID).set(memberDoc(OTHER_SCHOOL_UID, "OFFICE_OPERATOR", perms({ transport: "edit", students: "edit" }), { allSchools: false, schools: [SCHOOL_2] }));
    await mCol.doc(LIBRARIAN_UID).set(memberDoc(LIBRARIAN_UID, "OFFICE_OPERATOR", perms({ stock: "edit" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(ACADEMIC_MGR_UID).set(memberDoc(ACADEMIC_MGR_UID, "OTHER", perms({ exams: "edit", timetable: "view" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(TEACHER_UID).set(memberDoc(TEACHER_UID, "TEACHER", perms({ attendance: "edit", marks: "edit", classDiary: "edit" }), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(DRIVER_UID).set(memberDoc(DRIVER_UID, "DRIVER", perms(), { allSchools: false, schools: [SCHOOL_1] }));
    await mCol.doc(HELPER_UID).set(memberDoc(HELPER_UID, "HELPER", perms(), { allSchools: false, schools: [SCHOOL_1] }));

    await db.doc(`organisations/${ORG_1}/busViewers/${BUS_KEY}`).set({
      schemaVersion: 1,
      orgId: ORG_1,
      busKey: BUS_KEY,
      guardianUids: [GUARDIAN_1_UID],
      truncated: false,
      updatedAtMs: Date.now() - 5000,
    });
    await db.doc(`organisations/${ORG_1}/busRoutes/${BUS_KEY}`).set(makeBusRoute());
    await db.doc(`organisations/${ORG_2}/busViewers/${BUS_KEY}`).set({
      schemaVersion: 1,
      orgId: ORG_2,
      busKey: BUS_KEY,
      guardianUids: [OTHER_ORG_GUARDIAN_UID],
      truncated: false,
      updatedAtMs: Date.now() - 5000,
    });
    await db.doc(`organisations/${ORG_2}/busRoutes/${BUS_KEY}`).set(makeBusRoute({ orgId: ORG_2 }));
  });
});

function dbFor(uid) {
  return uid
    ? testEnv.authenticatedContext(uid, { email: `${uid}@school.test`, email_verified: true }).firestore()
    : testEnv.unauthenticatedContext().firestore();
}

// =============================================================================
// 1. busRoutes ACCESS CONTROL & TENANT ISOLATION
// =============================================================================

test("busRoutes: listed guardian gets route; unlisted guardian, driver, helper, outsider, anon, cross-org denied; guardian list denied", async () => {
  const path1 = `organisations/${ORG_1}/busRoutes/${BUS_KEY}`;
  await assertSucceeds(dbFor(GUARDIAN_1_UID).doc(path1).get());
  await assertSucceeds(dbFor(OWNER_UID).doc(path1).get());
  await assertSucceeds(dbFor(TRANSPORT_VIEW_UID).doc(path1).get());
  await assertSucceeds(dbFor(TRANSPORT_EDIT_UID).doc(path1).get());
  await assertSucceeds(dbFor(SETTINGS_EDIT_UID).doc(path1).get());

  // Denied get
  await assertFails(dbFor(GUARDIAN_UNLISTED_UID).doc(path1).get());
  await assertFails(dbFor(OTHER_ORG_GUARDIAN_UID).doc(path1).get());
  await assertFails(dbFor(DRIVER_UID).doc(path1).get());
  await assertFails(dbFor(HELPER_UID).doc(path1).get());
  await assertFails(dbFor(OUTSIDER_UID).doc(path1).get());
  await assertFails(dbFor(null).doc(path1).get());

  // List: staff allowed, guardian & outsider & driver denied
  await assertSucceeds(dbFor(OWNER_UID).collection(`organisations/${ORG_1}/busRoutes`).get());
  await assertSucceeds(dbFor(TRANSPORT_VIEW_UID).collection(`organisations/${ORG_1}/busRoutes`).get());
  await assertFails(dbFor(GUARDIAN_1_UID).collection(`organisations/${ORG_1}/busRoutes`).get());
  await assertFails(dbFor(DRIVER_UID).collection(`organisations/${ORG_1}/busRoutes`).get());
  await assertFails(dbFor(OUTSIDER_UID).collection(`organisations/${ORG_1}/busRoutes`).get());

  // Cross-org: ORG_1 guardian cannot read ORG_2 route
  await assertFails(dbFor(GUARDIAN_1_UID).doc(`organisations/${ORG_2}/busRoutes/${BUS_KEY}`).get());
});

test("busRoutes: write roles, teardown-only delete, and empty shifts for deactivated bus", async () => {
  const newPath = `organisations/${ORG_1}/busRoutes/${BUS_KEY_2}`;
  const validVan = makeBusRoute({
    busKey: BUS_KEY_2,
    vehicleClass: "VAN",
    truncated: true,
  });

  await assertSucceeds(dbFor(TRANSPORT_EDIT_UID).doc(newPath).set(validVan));
  await assertSucceeds(dbFor(SETTINGS_EDIT_UID).doc(newPath).set({ ...validVan, shifts: [] }));
  await assertSucceeds(dbFor(OWNER_UID).doc(newPath).set(validVan));

  // Denied writes
  await assertFails(dbFor(TRANSPORT_VIEW_UID).doc(newPath).set(validVan));
  await assertFails(dbFor(TEACHER_UID).doc(newPath).set(validVan));
  await assertFails(dbFor(DRIVER_UID).doc(newPath).set(validVan));
  await assertFails(dbFor(HELPER_UID).doc(newPath).set(validVan));
  await assertFails(dbFor(GUARDIAN_1_UID).doc(newPath).set(validVan));
  await assertFails(dbFor(OUTSIDER_UID).doc(newPath).set(validVan));

  // Delete: denied outside teardown even for Owner
  await assertFails(dbFor(OWNER_UID).doc(newPath).delete());
  await assertFails(dbFor(TRANSPORT_EDIT_UID).doc(newPath).delete());

  // Allowed during org teardown (OWNER deleting org doc in the same batch: u(O))
  const tdOrg = "org_td_m17";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`organisations/${tdOrg}`).set({ name: "TD Org", code: "td-m17", ownerUid: OWNER_UID });
    await db.doc(`organisations/${tdOrg}/members/${OWNER_UID}`).set(memberDoc(OWNER_UID, "OWNER", perms()));
    await db.doc(`organisations/${tdOrg}/busRoutes/${BUS_KEY_2}`).set(
      makeBusRoute({ orgId: tdOrg, busKey: BUS_KEY_2 })
    );
  });
  const ownerDb = dbFor(OWNER_UID);
  const tdBatch = ownerDb.batch();
  tdBatch.delete(ownerDb.doc(`organisations/${tdOrg}/busRoutes/${BUS_KEY_2}`));
  tdBatch.delete(ownerDb.doc(`organisations/${tdOrg}`));
  await assertSucceeds(tdBatch.commit());
});

// =============================================================================
// 2. busRoutes SCHEMA VALIDATION (GOLDEN & NEGATIVE FIXTURES)
// =============================================================================

test("busRoutes: rejects partial coords, PII keys, 41 stops, bad vehicleClass, >2 shifts, bad timeLabel, out-of-range coords", async () => {
  const badCoords = loadJson("tests/fixtures/driver-link/busRoute_invalid_coords.json");
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/${badCoords.busKey}`).set({
    ...badCoords, updatedAtMs: Date.now() - 1000,
  }));

  const pii = loadJson("tests/fixtures/driver-link/busRoute_pii.json");
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/${pii.busKey}`).set({
    ...pii, updatedAtMs: Date.now() - 1000,
  }));

  const stops41 = loadJson("tests/fixtures/driver-link/busRoute_41_stops.json");
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/${stops41.busKey}`).set({
    ...stops41, updatedAtMs: Date.now() - 1000,
  }));

  // Bad vehicleClass
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_vc`).set(
    makeBusRoute({ busKey: "b_bad_vc", vehicleClass: "AUTO" })
  ));
  // Bad orgId mismatch
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_org`).set(
    makeBusRoute({ orgId: ORG_2, busKey: "b_bad_org" })
  ));
  // Bad busKey mismatch
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_key`).set(
    makeBusRoute({ busKey: "other_key" })
  ));
  // 3 shifts (> 2)
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_3shifts`).set(
    makeBusRoute({
      busKey: "b_3shifts",
      shifts: [
        { shift: "MORNING", stops: [] },
        { shift: "EVENING", stops: [] },
        { shift: "MORNING", stops: [] },
      ],
    })
  ));
  // Invalid shift label
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_sh`).set(
    makeBusRoute({
      busKey: "b_bad_sh",
      shifts: [{ shift: "NIGHT", stops: [] }],
    })
  ));
  // Out-of-range latitude
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_lat`).set(
    makeBusRoute({
      busKey: "b_bad_lat",
      shifts: [{
        shift: "MORNING",
        stops: [{ order: 1, name: "Bad Lat", timeLabel: "07:15", lat: 95.0, lng: 80.0 }],
      }],
    })
  ));
  // Bad timeLabel
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_tm`).set(
    makeBusRoute({
      busKey: "b_bad_tm",
      shifts: [{
        shift: "MORNING",
        stops: [{ order: 1, name: "Bad Time", timeLabel: "25:99" }],
      }],
    })
  ));
  // Extra key on stop (PII phone)
  await assertFails(dbFor(OWNER_UID).doc(`organisations/${ORG_1}/busRoutes/b_bad_stop_k`).set(
    makeBusRoute({
      busKey: "b_bad_stop_k",
      shifts: [{
        shift: "MORNING",
        stops: [{ order: 1, name: "Stop", timeLabel: "07:15", driverPhone: "9876543210" }],
      }],
    })
  ));
});

// =============================================================================
// 3. childSummaries M17 GOLDEN FIXTURE & WORST-CASE 1,000-EXPRESSION CHECK
// =============================================================================

test("childSummaries: golden v1-rich-m17.json passes schema & size < 90KB; guardian reads; guardian blocked from content edit", async () => {
  const rawBytes = fs.statSync(path.join(__dirname, "tests/fixtures/parent-link/v1-rich-m17.json")).size;
  assert.ok(rawBytes < 90_000, `v1-rich-m17.json must be < 90,000 B (actual ${rawBytes} B)`);

  const docPath = `organisations/${ORG_1}/childSummaries/${CHILD_KEY}`;
  const doc = makeM17ChildSummary();
  await assertSucceeds(dbFor(OWNER_UID).doc(docPath).set({ ...doc, guardianUids: [] }));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(docPath).set(doc);
  });
  await assertSucceeds(dbFor(GUARDIAN_1_UID).doc(docPath).get());
  await assertFails(dbFor(GUARDIAN_UNLISTED_UID).doc(docPath).get());
  await assertFails(dbFor(GUARDIAN_1_UID).doc(docPath).update({ calendar: [] }));
  await assertFails(dbFor(GUARDIAN_1_UID).doc(docPath).update({ timetable: { updatedAtMs: Date.now(), days: [] } }));
});

test("childSummaries: worst-case M8+M9+M11+M17 CREATE and UPDATE pass under 1,000-expression ceiling for Owner, Librarian, Academic Manager, Teacher", async () => {
  const roles = [
    ["owner", OWNER_UID],
    ["librarian", LIBRARIAN_UID],
    ["acad_mgr", ACADEMIC_MGR_UID],
    ["teacher", TEACHER_UID],
  ];
  for (const [label, uid] of roles) {
    const childKey = `stu_worst_${label}`;
    const docRef = dbFor(uid).doc(`organisations/${ORG_1}/childSummaries/${childKey}`);
    const payload = makeWorstCaseM17Summary(childKey, { guardianUids: [] });
    await assertSucceeds(docRef.set(payload), `${label} CREATE worst-case M17 must succeed`);
    await assertSucceeds(
      docRef.set({ ...payload, summaryHash: "b".repeat(64), updatedAtMs: Date.now() - 500 }),
      `${label} UPDATE worst-case M17 must succeed`
    );
  }
});

// =============================================================================
// 4. childSummaries M17 NEGATIVE VALIDATION TESTS
// =============================================================================

test("childSummaries: rejects 61 diary entries, bad transport fields, timetable PII/bounds, calendar PII/bounds", async () => {
  const writeChild = (id, overrides) =>
    dbFor(OWNER_UID).doc(`organisations/${ORG_1}/childSummaries/${id}`).set(
      makeM17ChildSummary({ childKey: id, ...overrides })
    );

  // 61 diary entries (> 60 cap)
  const diary61 = Array.from({ length: 61 }, (_, i) => ({
    id: `d_${i}`, date: "2026-12-10", subject: "Maths", shortText: `HW ${i}`, kind: "HOMEWORK",
  }));
  await assertFails(writeChild("bad_diary61", { diary: diary61 }));

  // Transport additive field violations
  await assertFails(writeChild("bad_tr_shift", { transport: { busName: "B1", busNumber: "UP32", stopName: "S1", shift: "NIGHT" } }));
  await assertFails(writeChild("bad_tr_order", { transport: { busName: "B1", busNumber: "UP32", stopName: "S1", pickupOrder: 100 } }));
  await assertFails(writeChild("bad_tr_time", { transport: { busName: "B1", busNumber: "UP32", stopName: "S1", pickupTime: "25:00" } }));
  await assertFails(writeChild("bad_tr_pii", { transport: { busName: "B1", busNumber: "UP32", stopName: "S1", driverPhone: "9876543210" } }));

  // Timetable violations (teacher PII, > 7 days, > 10 periods, subject > 40 chars, n > 12)
  await assertFails(writeChild("bad_tt_teacher", {
    timetable: {
      updatedAtMs: Date.now() - 1000,
      days: [{ day: 1, periods: [{ n: 1, subject: "Maths", time: "08:00-08:40", teacherName: "Mr Sharma" }] }],
    },
  }));
  await assertFails(writeChild("bad_tt_8days", {
    timetable: {
      updatedAtMs: Date.now() - 1000,
      days: Array.from({ length: 8 }, (_, i) => ({ day: (i % 7) + 1, periods: [] })),
    },
  }));
  await assertFails(writeChild("bad_tt_11periods", {
    timetable: {
      updatedAtMs: Date.now() - 1000,
      days: [{ day: 1, periods: Array.from({ length: 11 }, (_, i) => ({ n: i + 1, subject: "Maths", time: "08:00-08:40" })) }],
    },
  }));
  await assertFails(writeChild("bad_tt_long_subj", {
    timetable: {
      updatedAtMs: Date.now() - 1000,
      days: [{ day: 1, periods: [{ n: 1, subject: "S".repeat(41), time: "08:00-08:40" }] }],
    },
  }));
  await assertFails(writeChild("bad_tt_n13", {
    timetable: {
      updatedAtMs: Date.now() - 1000,
      days: [{ day: 1, periods: [{ n: 13, subject: "Maths", time: "08:00-08:40" }] }],
    },
  }));

  // Calendar violations (> 20 items, bad kind, bad dateIso, endDateIso < dateIso, extra roomNo key)
  await assertFails(writeChild("bad_cal_21", {
    calendar: Array.from({ length: 21 }, (_, i) => ({
      dateIso: `2027-01-${String((i % 28) + 1).padStart(2, "0")}`,
      title: `Item ${i}`,
      kind: "EVENT",
    })),
  }));
  await assertFails(writeChild("bad_cal_kind", {
    calendar: [{ dateIso: "2027-01-10", title: "Bad Kind", kind: "MEETING" }],
  }));
  await assertFails(writeChild("bad_cal_date", {
    calendar: [{ dateIso: "10-01-2027", title: "Bad Date", kind: "HOLIDAY" }],
  }));
  await assertFails(writeChild("bad_cal_end_lt", {
    calendar: [{ dateIso: "2027-01-15", endDateIso: "2027-01-10", title: "Reversed", kind: "HOLIDAY" }],
  }));
  await assertFails(writeChild("bad_cal_room", {
    calendar: [{ dateIso: "2027-01-15", title: "Exam", kind: "EXAM", roomNo: "101" }],
  }));
});
