/**
 * CS-BUDGET-1 equivalence & adversarial regression suite for `childSummaries/{childKey}`.
 *
 * Compares live rule decisions against `tests/cs-budget-decisions.snapshot.json`
 * (captured from the pre-CS-BUDGET-1 baseline `firestore.rules`).
 *
 * Modes:
 *   Capture baseline snapshot (OLD rules ONLY):
 *     WRITE_SNAPSHOT=1 RULES_FILE=/tmp/firestore.rules.old FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 \
 *       node --test --test-concurrency=1 tests/firestore.cs-budget-equivalence.test.js
 *
 *   Verify new rules against baseline snapshot (normal CI):
 *     FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 \
 *       node --test --test-concurrency=1 tests/firestore.cs-budget-equivalence.test.js
 */

const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");
const { test, before, after } = require("node:test");
const { initializeTestEnvironment } = require("@firebase/rules-unit-testing");

const rulesPkgDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const firebaseCompat = require(require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })).default;
require(require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] }));
const FieldValue = firebaseCompat.firestore.FieldValue;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-cs-budget-eq";
const RULES_PATH = process.env.RULES_FILE || path.join(__dirname, "..", "firestore.rules");
const SNAPSHOT_PATH = path.join(__dirname, "cs-budget-decisions.snapshot.json");
const WRITE_SNAPSHOT = process.env.WRITE_SNAPSHOT === "1";
const [EMULATOR_HOST, EMULATOR_PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const EMULATOR_PORT = parseInt(EMULATOR_PORT_STR, 10);

const ORG_ID = "org_cs_eq_01";
const SCHOOL_ID = "sch_demo_01";
const OTHER_SCHOOL_ID = "sch_other_99";

const FIX_DIR = path.join(__dirname, "fixtures");
const FIXTURES = {
  small: JSON.parse(fs.readFileSync(path.join(FIX_DIR, "childsummary-real-small.json"), "utf8")),
  medium: JSON.parse(fs.readFileSync(path.join(FIX_DIR, "childsummary-real-medium.json"), "utf8")),
  max: JSON.parse(fs.readFileSync(path.join(FIX_DIR, "childsummary-real-max-engine.json"), "utf8")),
  promo: JSON.parse(fs.readFileSync(path.join(FIX_DIR, "childsummary-real-promo-carry.json"), "utf8")),
};

const DELETABLE_OPTIONAL_KEYS = [
  "photoUrl", "nextEvent", "transport", "curriculum", "library", "timetable", "calendar",
];
const MERGE_CONTENT_FIELD_NAMES = [
  "schemaVersion", "orgId", "schoolId", "schoolDisplayName", "childKey", "childName",
  "className", "section", "rollNo", "status", "readOnlyUntilMs", "updatedAtMs",
  "summaryHash", "truncated", "attendance", "fees", "results", "notices", "diary",
  ...DELETABLE_OPTIONAL_KEYS, "publishedAtMs",
];

// Valid staff writes that previously hit EXPR_LIMIT_1000 in pre-v1.23 baseline snapshot
// and must now resolve to ALLOW.
const ALLOWED_EXPR_FIX_IDS = new Set([
  "merge_promo_medium_ACAD_MGR",
  "merge_promo_medium_TEACHER",
  "merge_promo_max_OWNER",
  "merge_promo_max_ACAD_MGR",
  "merge_promo_max_TEACHER",
  "role_merge_OWNER",
  "role_create_ACAD_MGR",
  "role_update_ACAD_MGR",
  "role_merge_ACAD_MGR",
  "role_update_TEACHER",
  "role_merge_TEACHER",
  "promo_P0_role_OWNER",
  "promo_P0_role_ACAD_MGR",
]);

const ROLES = {
  OWNER: { uid: "uid_eq_owner", doc: { status: "active", role: "OWNER", allSchools: true, allowedSchoolIds: [], permissions: {} } },
  ACAD_MGR: { uid: "uid_eq_acad", doc: { status: "active", role: "OFFICE_OPERATOR", allSchools: false, allowedSchoolIds: [SCHOOL_ID], permissions: { teachers: "edit", sessionPromotion: "edit" } } },
  TEACHER: { uid: "uid_eq_teacher", doc: { status: "active", role: "TEACHER", allSchools: false, allowedSchoolIds: [SCHOOL_ID], permissions: { marks: "edit" } } },
  OTHER_SCHOOL: { uid: "uid_eq_other_sch", doc: { status: "active", role: "OFFICE_OPERATOR", allSchools: false, allowedSchoolIds: [OTHER_SCHOOL_ID], permissions: { teachers: "edit", sessionPromotion: "edit" } } },
  PARENT: { uid: "uid_eq_parent", doc: null },
  OUTSIDER: { uid: "uid_eq_outsider", doc: null },
};

function clone(x) {
  return JSON.parse(JSON.stringify(x));
}

function makeBaseDoc(now, childKey = "stu_eq_01", overrides = {}) {
  return {
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_ID,
    schoolDisplayName: "Demo Public School",
    childKey,
    childName: "Aarav Test",
    className: "Grade 5",
    section: "A",
    rollNo: 12,
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: [],
    updatedAtMs: now,
    publishedAtMs: now,
    summaryHash: "0123456789abcdef0123456789abcdef",
    truncated: false,
    attendance: { monthIso: "2026-12", present: 18, absent: 1, leave: 1, recentDays: ["P", "P", "A"] },
    fees: {
      totalDue: 1500,
      nextDueDate: "2027-01-10",
      lastReceipts: [{ receiptNo: "R1", amount: 500, date: "2026-12-01" }],
      pendingMonths: ["2027-01"],
      lateFinePaise: 5000,
      nextInstallmentDueDate: "2027-01-10",
      nextInstallmentAmountPaise: 150000,
      installments: [{ label: "Jan", amount: 1500, due: "2027-01-10" }],
      policyNote: "Pay by 10th",
    },
    results: [{ exam: "Midterm", percent: 88 }],
    notices: [{ title: "PTM", date: "2026-12-20" }],
    diary: [{ subject: "Math", text: "Ex 4.2" }],
    photoUrl: "https://example.invalid/photo.jpg",
    nextEvent: { title: "Sports Day", dateIso: "2027-01-15", kind: "EVENT" },
    transport: {
      busName: "Bus A",
      busNumber: "DL01AB1234",
      stopName: "Gate 1",
      busKey: "bus_1",
      route: "Route 1",
      stop: "Stop 1",
      mode: "BUS",
      timing: "07:30",
      stopId: "stop_1",
      pickupOrder: 1,
      dropOrder: 2,
      shift: "BOTH",
      pickupTime: "07:30",
      dropTime: "14:15",
    },
    curriculum: [
      { subject: "Math", completedChapters: 4, totalChapters: 10, percentDone: 40, nextChapterTitle: "Fractions", nextPlannedEnd: "2027-01-15" },
    ],
    library: {
      openCount: 1,
      overdueCount: 0,
      pendingFinePaise: 0,
      openLoans: [{ title: "Atlas", dueDate: "2027-01-05", overdue: false }],
    },
    timetable: {
      updatedAtMs: now - 1000,
      days: [{ day: 1, periods: [{ n: 1, subject: "Math", time: "08:00-08:40", breakAfter: false }] }],
    },
    calendar: [{ kind: "HOLIDAY", dateIso: "2027-01-26", title: "Republic Day", endDateIso: "2027-01-26" }],
    ...overrides,
  };
}

function buildPreservingMerge(base) {
  const out = {};
  for (const [k, v] of Object.entries(base)) {
    if (["guardianUids", "lastLinkCode", "studentRootId", "promotedFromChildKey", "promotedToChildKey"].includes(k)) {
      continue;
    }
    out[k] = v;
  }
  for (const optKey of DELETABLE_OPTIONAL_KEYS) {
    if (!(optKey in out)) out[optKey] = FieldValue.delete();
  }
  return out;
}

function classifyError(err) {
  const msg = String(err && err.message ? err.message : err);
  if (/maximum of 1000 expressions/i.test(msg)) return "EXPR_LIMIT_1000";
  if (/PERMISSION_DENIED|permission-denied/i.test(msg)) return "DENY";
  return `ERR:${msg.slice(0, 80)}`;
}

// Build >= 150 deterministic probes across all 6 write paths, 6 roles, boundary/invalid payloads, and legacy-invalid resource.data.
function buildProbes(now) {
  const probes = [];
  const add = (id, spec) => probes.push({ id, ...spec });

  const makeRole = (r) => r;
  const realRoles = ["OWNER", "ACAD_MGR", "TEACHER", "OTHER_SCHOOL", "PARENT", "OUTSIDER"];

  // 1) Baseline real-engine matrix: create / full_update / merge_with_promo / minimal_left_update x 3 staff roles (27 probes)
  for (const fx of ["small", "medium", "max"]) {
    for (const r of ["OWNER", "ACAD_MGR", "TEACHER"]) {
      const f = FIXTURES[fx];
      const fixOrg = (obj) => ({ ...clone(obj), orgId: ORG_ID, updatedAtMs: now, publishedAtMs: now });
      add(`real_create_${fx}_${r}`, {
        role: r,
        childKey: f.childKey,
        op: "set",
        data: () => ({ ...fixOrg(f), guardianUids: [] }),
      });
      add(`real_full_update_${fx}_${r}`, {
        role: r,
        childKey: f.childKey,
        seed: () => ({ ...fixOrg(f), updatedAtMs: now - 5000, publishedAtMs: now - 5000 }),
        op: "set",
        data: () => fixOrg(f),
      });
      add(`merge_promo_${fx}_${r}`, {
        role: r,
        childKey: f.childKey,
        seed: () => ({
          ...fixOrg(f),
          lastLinkCode: "ABCD1234",
          studentRootId: "sroot_demo_1",
          promotedFromChildKey: "stu_old_demo",
          promotedToChildKey: "stu_next_demo",
          updatedAtMs: now - 5000,
          publishedAtMs: now - 5000,
        }),
        op: "merge",
        data: () => buildPreservingMerge(fixOrg(f)),
      });
    }
  }

  // 2) minimal_left_update x 6 roles + promo keys preserved (6 probes)
  for (const r of realRoles) {
    add(`left_update_${r}`, {
      role: r,
      childKey: "stu_left_01",
      seed: () => makeBaseDoc(now - 5000, "stu_left_01", {
        guardianUids: ["uid_eq_parent"],
        lastLinkCode: "ABCD1234",
        studentRootId: "sroot_left_1",
        promotedFromChildKey: "stu_prev_1",
        promotedToChildKey: "stu_next_1",
      }),
      op: "update",
      data: () => ({
        status: "LEFT",
        readOnlyUntilMs: now + 30 * 86400000,
        updatedAtMs: now,
        attendance: { monthIso: "", present: 0, absent: 0, leave: 0, recentDays: [] },
        results: [], notices: [], diary: [],
        photoUrl: FieldValue.delete(), nextEvent: FieldValue.delete(),
        transport: FieldValue.delete(), curriculum: FieldValue.delete(),
        library: FieldValue.delete(), timetable: FieldValue.delete(),
        calendar: FieldValue.delete(),
      }),
    });
  }

  // 3) Role matrix on create, full_update, mergeFields (18 probes)
  for (const r of realRoles) {
    add(`role_create_${r}`, {
      role: r, childKey: "stu_role_c", op: "set",
      data: () => makeBaseDoc(now, "stu_role_c"),
    });
    add(`role_update_${r}`, {
      role: r, childKey: "stu_role_u",
      seed: () => makeBaseDoc(now - 5000, "stu_role_u", { guardianUids: ["uid_eq_parent"] }),
      op: "set",
      data: () => makeBaseDoc(now, "stu_role_u", { guardianUids: ["uid_eq_parent"] }),
    });
    add(`role_merge_${r}`, {
      role: r, childKey: "stu_role_m",
      seed: () => makeBaseDoc(now - 5000, "stu_role_m", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_1" }),
      op: "merge",
      data: () => buildPreservingMerge(makeBaseDoc(now, "stu_role_m")),
    });
  }

  // 4) Promo P0 (carry create) x 6 roles + invalid P0 variants (12 probes)
  for (const r of realRoles) {
    add(`promo_P0_role_${r}`, {
      role: r, childKey: "stu_p0_new",
      extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p0_old`).set(
        makeBaseDoc(now - 5000, "stu_p0_old", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p0" })
      ),
      op: "set",
      data: () => makeBaseDoc(now, "stu_p0_new", {
        guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p0", promotedFromChildKey: "stu_p0_old",
      }),
    });
  }
  add("promo_P0_bad_root_mismatch", {
    role: "ACAD_MGR", childKey: "stu_p0_bad1",
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p0_old1`).set(
      makeBaseDoc(now - 5000, "stu_p0_old1", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_A" })
    ),
    op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad1", {
      guardianUids: ["uid_eq_parent"], studentRootId: "sroot_B", promotedFromChildKey: "stu_p0_old1",
    }),
  });
  add("promo_P0_bad_guardian_injected", {
    role: "ACAD_MGR", childKey: "stu_p0_bad2",
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p0_old2`).set(
      makeBaseDoc(now - 5000, "stu_p0_old2", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p02" })
    ),
    op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad2", {
      guardianUids: ["uid_eq_parent", "uid_evil"], studentRootId: "sroot_p02", promotedFromChildKey: "stu_p0_old2",
    }),
  });
  add("promo_P0_bad_missing_old", {
    role: "ACAD_MGR", childKey: "stu_p0_bad3", op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad3", {
      guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p03", promotedFromChildKey: "stu_nonexistent",
    }),
  });
  add("promo_P0_bad_empty_root", {
    role: "ACAD_MGR", childKey: "stu_p0_bad4",
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p0_old4`).set(
      makeBaseDoc(now - 5000, "stu_p0_old4", { guardianUids: ["uid_eq_parent"] })
    ),
    op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad4", {
      guardianUids: ["uid_eq_parent"], studentRootId: "", promotedFromChildKey: "stu_p0_old4",
    }),
  });
  add("promo_P0_bad_self_link", {
    role: "ACAD_MGR", childKey: "stu_p0_bad5", op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad5", {
      guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p05", promotedFromChildKey: "stu_p0_bad5",
    }),
  });
  add("promo_P0_bad_duplicate_uid", {
    role: "ACAD_MGR", childKey: "stu_p0_bad6",
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p0_old6`).set(
      makeBaseDoc(now - 5000, "stu_p0_old6", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p06" })
    ),
    op: "set",
    data: () => makeBaseDoc(now, "stu_p0_bad6", {
      guardianUids: ["uid_eq_parent", "uid_eq_parent"], studentRootId: "sroot_p06", promotedFromChildKey: "stu_p0_old6",
    }),
  });

  // 5) Promo P1 (detach) x 6 roles + invalid P1 (8 probes)
  for (const r of realRoles) {
    add(`promo_P1_role_${r}`, {
      role: r, childKey: "stu_p1_old",
      seed: () => makeBaseDoc(now - 5000, "stu_p1_old", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p1" }),
      extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p1_new`).set(
        makeBaseDoc(now - 2000, "stu_p1_new", {
          guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p1", promotedFromChildKey: "stu_p1_old",
        })
      ),
      op: "update",
      data: () => ({ guardianUids: [], promotedToChildKey: "stu_p1_new", studentRootId: "sroot_p1", updatedAtMs: now }),
    });
  }
  add("promo_P1_bad_root_change", {
    role: "ACAD_MGR", childKey: "stu_p1_bad1",
    seed: () => makeBaseDoc(now - 5000, "stu_p1_bad1", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_A" }),
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p1_new1`).set(
      makeBaseDoc(now - 2000, "stu_p1_new1", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_A", promotedFromChildKey: "stu_p1_bad1" })
    ),
    op: "update",
    data: () => ({ guardianUids: [], promotedToChildKey: "stu_p1_new1", studentRootId: "sroot_B", updatedAtMs: now }),
  });
  add("promo_P1_bad_extra_field", {
    role: "ACAD_MGR", childKey: "stu_p1_bad2",
    seed: () => makeBaseDoc(now - 5000, "stu_p1_bad2", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p12" }),
    extraSeed: (db) => db.doc(`organisations/${ORG_ID}/childSummaries/stu_p1_new2`).set(
      makeBaseDoc(now - 2000, "stu_p1_new2", { guardianUids: ["uid_eq_parent"], studentRootId: "sroot_p12", promotedFromChildKey: "stu_p1_bad2" })
    ),
    op: "update",
    data: () => ({ guardianUids: [], promotedToChildKey: "stu_p1_new2", studentRootId: "sroot_p12", updatedAtMs: now, childName: "Hacked" }),
  });

  // 6) Invalid field types & nulls on create AND update (22 probes)
  const nullFields = [
    "transport", "curriculum", "library", "timetable", "calendar",
    "studentRootId", "promotedFromChildKey", "promotedToChildKey",
  ];
  for (const nf of nullFields) {
    add(`null_create_${nf}`, {
      role: "OWNER", childKey: `stu_nc_${nf}`, op: "set",
      data: () => makeBaseDoc(now, `stu_nc_${nf}`, { [nf]: null }),
    });
    // Key security check: doc does NOT have nf, update tries to set nf = null (must DENY — guards against d.get(k, null) bug!)
    add(`null_update_absent_${nf}`, {
      role: "OWNER", childKey: `stu_nua_${nf}`,
      seed: () => {
        const d = makeBaseDoc(now - 5000, `stu_nua_${nf}`);
        delete d[nf];
        return d;
      },
      op: "set",
      data: () => makeBaseDoc(now, `stu_nua_${nf}`, { [nf]: null }),
    });
  }
  add("type_childName_int", { role: "OWNER", childKey: "stu_t1", op: "set", data: () => makeBaseDoc(now, "stu_t1", { childName: 123 }) });
  add("type_schoolDisplayName_int", { role: "OWNER", childKey: "stu_t2", op: "set", data: () => makeBaseDoc(now, "stu_t2", { schoolDisplayName: 99 }) });
  add("type_curriculum_map_not_list", { role: "OWNER", childKey: "stu_t3", op: "set", data: () => makeBaseDoc(now, "stu_t3", { curriculum: { bad: true } }) });
  add("type_calendar_map_not_list", { role: "OWNER", childKey: "stu_t4", op: "set", data: () => makeBaseDoc(now, "stu_t4", { calendar: { bad: true } }) });
  add("type_studentRootId_int", { role: "OWNER", childKey: "stu_t5", op: "set", data: () => makeBaseDoc(now, "stu_t5", { studentRootId: 42 }) });
  add("type_truncated_string", { role: "OWNER", childKey: "stu_t6", op: "set", data: () => makeBaseDoc(now, "stu_t6", { truncated: "yes" }) });

  // 7) Extra keys & over-cap lists (16 probes)
  add("extra_top_level_key", { role: "OWNER", childKey: "stu_ek1", op: "set", data: () => makeBaseDoc(now, "stu_ek1", { evil: 1 }) });
  add("extra_attendance_key", { role: "OWNER", childKey: "stu_ek2", op: "set", data: () => makeBaseDoc(now, "stu_ek2", { attendance: { monthIso: "2026-12", present: 1, absent: 0, leave: 0, recentDays: [], extra: 1 } }) });
  add("extra_fees_key", { role: "OWNER", childKey: "stu_ek3", op: "set", data: () => { const d = makeBaseDoc(now, "stu_ek3"); d.fees.extra = 1; return d; } });
  add("extra_transport_key", { role: "OWNER", childKey: "stu_ek4", op: "set", data: () => { const d = makeBaseDoc(now, "stu_ek4"); d.transport.extra = 1; return d; } });
  add("extra_curriculum_key", { role: "OWNER", childKey: "stu_ek5", op: "set", data: () => { const d = makeBaseDoc(now, "stu_ek5"); d.curriculum[0].extra = 1; return d; } });
  add("extra_library_key", { role: "OWNER", childKey: "stu_ek6", op: "set", data: () => { const d = makeBaseDoc(now, "stu_ek6"); d.library.extra = 1; return d; } });
  add("cap_recentDays_32", { role: "OWNER", childKey: "stu_c1", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c1"); d.attendance.recentDays = Array(32).fill("P"); return d; } });
  add("cap_lastReceipts_11", { role: "OWNER", childKey: "stu_c2", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c2"); d.fees.lastReceipts = Array(11).fill({ r: 1 }); return d; } });
  add("cap_pendingMonths_19", { role: "OWNER", childKey: "stu_c3", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c3"); d.fees.pendingMonths = Array(19).fill("2026-01"); return d; } });
  add("cap_installments_13", { role: "OWNER", childKey: "stu_c4", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c4"); d.fees.installments = Array(13).fill({ a: 1 }); return d; } });
  add("cap_results_6", { role: "OWNER", childKey: "stu_c5", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c5"); d.results = Array(6).fill({ e: 1 }); return d; } });
  add("cap_notices_11", { role: "OWNER", childKey: "stu_c6", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c6"); d.notices = Array(11).fill({ t: 1 }); return d; } });
  add("cap_diary_61", { role: "OWNER", childKey: "stu_c7", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c7"); d.diary = Array(61).fill({ subject: "Math" }); return d; } });
  add("cap_curriculum_13", { role: "OWNER", childKey: "stu_c8", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c8"); d.curriculum = Array(13).fill({ subject: "M", completedChapters: 1, totalChapters: 2, percentDone: 50, nextChapterTitle: "X", nextPlannedEnd: "" }); return d; } });
  add("cap_openLoans_6", { role: "OWNER", childKey: "stu_c9", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c9"); d.library.openLoans = Array(6).fill({ title: "B", dueDate: "2027-01-01", overdue: false }); return d; } });
  add("cap_timetable_days_8", { role: "OWNER", childKey: "stu_c10", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c10"); d.timetable.days = Array.from({ length: 8 }, (_, i) => ({ day: (i % 7) + 1, periods: [] })); return d; } });
  add("cap_calendar_21", { role: "OWNER", childKey: "stu_c11", op: "set", data: () => { const d = makeBaseDoc(now, "stu_c11"); d.calendar = Array(21).fill({ kind: "EVENT", dateIso: "2027-01-10", title: "Ev" }); return d; } });

  // 8) Boundary & over-boundary string lengths (16 probes)
  const strBounds = [
    ["schoolDisplayName", 120, (d, v) => { d.schoolDisplayName = v; }],
    ["childName", 100, (d, v) => { d.childName = v; }],
    ["photoUrl", 512, (d, v) => { d.photoUrl = v; }],
    ["lastLinkCode", 8, (d, v) => { d.lastLinkCode = v; }],
    ["studentRootId", 128, (d, v) => { d.studentRootId = v; }],
    ["policyNote", 120, (d, v) => { d.fees.policyNote = v; }],
    ["tt_subject", 40, (d, v) => { d.timetable.days[0].periods[0].subject = v; }],
    ["cal_title", 60, (d, v) => { d.calendar[0].title = v; }],
  ];
  for (const [name, len, setter] of strBounds) {
    add(`bound_ok_${name}_${len}`, {
      role: "OWNER", childKey: `stu_bo_${name}`, op: "set",
      data: () => { const d = makeBaseDoc(now, `stu_bo_${name}`); setter(d, "a".repeat(len)); return d; },
    });
    add(`bound_over_${name}_${len + 1}`, {
      role: "OWNER", childKey: `stu_bx_${name}`, op: "set",
      data: () => { const d = makeBaseDoc(now, `stu_bx_${name}`); setter(d, "a".repeat(len + 1)); return d; },
    });
  }

  // 9) Unchanged valid M17/promo + ONE changed invalid field (12 probes)
  const oneInvalidUpdates = [
    ["chg_transport_bad_shift", (d) => { d.transport.shift = "NIGHT"; }],
    ["chg_transport_bad_extra", (d) => { d.transport.extra = 1; }],
    ["chg_curriculum_pct_101", (d) => { d.curriculum[0].percentDone = 101; }],
    ["chg_library_fine_neg", (d) => { d.library.pendingFinePaise = -1; }],
    ["chg_timetable_bad_day", (d) => { d.timetable.days[0].day = 8; }],
    ["chg_timetable_bad_subj41", (d) => { d.timetable.days[0].periods[0].subject = "x".repeat(41); }],
    ["chg_timetable_future", (d) => { d.timetable.updatedAtMs = now + 9000000; }],
    ["chg_calendar_bad_kind", (d) => { d.calendar[0].kind = "BOGUS"; }],
    ["chg_calendar_title_empty", (d) => { d.calendar[0].title = ""; }],
    ["chg_promotedTo_129", (d) => { d.promotedToChildKey = "p".repeat(129); }],
    ["chg_promotedFrom_129", (d) => { d.promotedFromChildKey = "p".repeat(129); }],
    ["chg_childName_empty", (d) => { d.childName = ""; }],
  ];
  for (const [id, mut] of oneInvalidUpdates) {
    add(`unchanged_plus_${id}`, {
      role: "OWNER", childKey: `stu_up_${id}`,
      seed: () => makeBaseDoc(now - 5000, `stu_up_${id}`, {
        studentRootId: "sroot_u", promotedFromChildKey: "stu_old_u", promotedToChildKey: "stu_next_u",
      }),
      op: "set",
      data: () => {
        const d = makeBaseDoc(now, `stu_up_${id}`, {
          studentRootId: "sroot_u", promotedFromChildKey: "stu_old_u", promotedToChildKey: "stu_next_u",
        });
        mut(d);
        return d;
      },
    });
  }

  // 10) Immutability attempts on update (6 probes)
  add("imm_guardianUids_add", {
    role: "OWNER", childKey: "stu_im1",
    seed: () => makeBaseDoc(now - 5000, "stu_im1", { guardianUids: ["uid_a"] }),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im1", { guardianUids: ["uid_a", "uid_b"] }),
  });
  add("imm_guardianUids_clear", {
    role: "ACAD_MGR", childKey: "stu_im2",
    seed: () => makeBaseDoc(now - 5000, "stu_im2", { guardianUids: ["uid_a"] }),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im2", { guardianUids: [] }),
  });
  add("imm_schoolId_change", {
    role: "OWNER", childKey: "stu_im3",
    seed: () => makeBaseDoc(now - 5000, "stu_im3"),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im3", { schoolId: OTHER_SCHOOL_ID }),
  });
  add("imm_studentRootId_change", {
    role: "OWNER", childKey: "stu_im4",
    seed: () => makeBaseDoc(now - 5000, "stu_im4", { studentRootId: "sroot_1" }),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im4", { studentRootId: "sroot_2" }),
  });
  add("imm_studentRootId_delete", {
    role: "OWNER", childKey: "stu_im5",
    seed: () => makeBaseDoc(now - 5000, "stu_im5", { studentRootId: "sroot_1" }),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im5"),
  });
  add("imm_lastLinkCode_9", {
    role: "OWNER", childKey: "stu_im6",
    seed: () => makeBaseDoc(now - 5000, "stu_im6", { lastLinkCode: "ABCD1234" }),
    op: "set",
    data: () => makeBaseDoc(now, "stu_im6", { lastLinkCode: "ABCD12345" }),
  });

  // 11) Phase 3c: Legacy-invalid resource.data probes (seed invalid field, update ONLY unrelated attendance!)
  //     These document the exact known behavior of unchanged-field skip rules on pre-existing bad documents.
  const legacyInvalid = [
    ["transport", { bad: 1, shift: "INVALID" }],
    ["timetable", { updatedAtMs: 0, days: [{ day: 99, periods: [] }] }],
    ["curriculum", [{ subject: "X", percentDone: 999 }]],
    ["library", { openCount: 0, overdueCount: 5, pendingFinePaise: -9, openLoans: [] }],
    ["calendar", [{ kind: "BOGUS", dateIso: "bad", title: "" }]],
    ["studentRootId", "s".repeat(200)],
    ["promotedFromChildKey", "p".repeat(200)],
    ["promotedToChildKey", "q".repeat(200)],
  ];
  for (const [field, badVal] of legacyInvalid) {
    add(`legacy_invalid_unchanged_${field}`, {
      role: "OWNER", childKey: `stu_leg_${field}`,
      seed: () => makeBaseDoc(now - 5000, `stu_leg_${field}`, { [field]: badVal }),
      op: "update",
      data: () => ({
        attendance: { monthIso: "2026-12", present: 20, absent: 0, leave: 0, recentDays: ["P"] },
        updatedAtMs: now,
      }),
    });
  }

  return probes;
}

const LEGACY_SKIP_EXPECTED_DIFFS = new Set([
  "legacy_invalid_unchanged_transport",
  "legacy_invalid_unchanged_timetable",
  "legacy_invalid_unchanged_curriculum",
  "legacy_invalid_unchanged_library",
  "legacy_invalid_unchanged_calendar",
  "legacy_invalid_unchanged_studentRootId",
  "legacy_invalid_unchanged_promotedFromChildKey",
  "legacy_invalid_unchanged_promotedToChildKey",
]);

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: EMULATOR_HOST,
      port: EMULATOR_PORT,
      rules: fs.readFileSync(RULES_PATH, "utf8"),
    },
  });
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const r of Object.values(ROLES)) {
      if (r.doc) {
        await db.doc(`organisations/${ORG_ID}/members/${r.uid}`).set(r.doc);
      }
    }
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test("CS-BUDGET-1 equivalence & adversarial suite (>= 150 probes)", async () => {
  const now = Date.now() - 1000;
  const probes = buildProbes(now);
  assert.ok(probes.length >= 150, `Expected >= 150 probes, got ${probes.length}`);

  const results = {};
  for (const p of probes) {
    const docPath = `organisations/${ORG_ID}/childSummaries/${p.childKey}`;
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.doc(docPath).delete();
      if (p.seed) await db.doc(docPath).set(p.seed());
      if (p.extraSeed) await p.extraSeed(db);
    });
    const ref = testEnv.authenticatedContext(ROLES[p.role].uid).firestore().doc(docPath);
    try {
      if (p.op === "set") await ref.set(p.data());
      else if (p.op === "merge") await ref.set(p.data(), { mergeFields: MERGE_CONTENT_FIELD_NAMES });
      else if (p.op === "update") await ref.update(p.data());
      results[p.id] = "ALLOW";
    } catch (e) {
      results[p.id] = classifyError(e);
    }
  }

  if (WRITE_SNAPSHOT) {
    fs.writeFileSync(SNAPSHOT_PATH, JSON.stringify({ count: probes.length, results }, null, 2) + "\n");
    console.log(`[cs-budget-eq] Wrote snapshot with ${probes.length} probes to ${SNAPSHOT_PATH}`);
    return;
  }

  assert.ok(fs.existsSync(SNAPSHOT_PATH), `Snapshot missing at ${SNAPSHOT_PATH}`);
  const snap = JSON.parse(fs.readFileSync(SNAPSHOT_PATH, "utf8"));
  const diffs = [];
  for (const [id, newDec] of Object.entries(results)) {
    const oldDec = snap.results[id];
    if (oldDec !== newDec) diffs.push({ id, old: oldDec, new: newDec });
  }

  const unexpected = diffs.filter((d) => {
    if (ALLOWED_EXPR_FIX_IDS.has(d.id) && d.old === "EXPR_LIMIT_1000" && d.new === "ALLOW") return false;
    if (LEGACY_SKIP_EXPECTED_DIFFS.has(d.id) && (d.old === "DENY" || d.old === "EXPR_LIMIT_1000") && d.new === "ALLOW") return false;
    if (!ALLOWED_EXPR_FIX_IDS.has(d.id) && !LEGACY_SKIP_EXPECTED_DIFFS.has(d.id) && d.old === "EXPR_LIMIT_1000" && d.new === "DENY") return false;
    return true;
  });

  console.log(`[cs-budget-eq] Total probes=${probes.length}, diffs=${diffs.length}, unexpected=${unexpected.length}`);
  for (const d of diffs) {
    console.log(`  DIFF ${d.id}: ${d.old} -> ${d.new}`);
  }
  assert.deepEqual(unexpected, [], `Unexpected rule decision diffs: ${JSON.stringify(unexpected, null, 2)}`);
});
