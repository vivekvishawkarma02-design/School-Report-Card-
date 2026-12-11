/**
 * TASK M4 — Universal Curriculum / Syllabus Tracker Firestore Rules Emulator Tests.
 *
 * Verifies role matrix & strict boundaries across:
 *   - organisations/{orgId}/curriculumPlans/{planId}
 *   - organisations/{orgId}/curriculumTemplates/{templateId}
 *   - organisations/{orgId}/curriculumSettings/{schoolId}
 *   - organisations/{orgId}/teacherScopes/{uid} (backward-compat + optional assignedClassSubjects)
 *   - organisations/{orgId}/auditLog/{entryId} (M4 targetTypes)
 */

const fs = require("node:fs");
const path = require("node:path");
const { test, before, after, beforeEach } = require("node:test");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const rulesPkgDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const firebaseCompat = require(require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })).default;
require(require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] }));

const Timestamp = firebaseCompat.firestore.Timestamp;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = process.env.RULES_FILE || path.join(__dirname, "firestore.rules");
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_m4_curr";
const OTHER_ORG_ID = "org_m4_other";
const SCHOOL_1 = "sch_m4_1";
const SCHOOL_2 = "sch_m4_2";

const UID_OWNER = "uid_m4_owner";
const UID_PRINCIPAL = "uid_m4_principal";
const UID_ACADEMIC_MGR = "uid_m4_acad_mgr";
const UID_TEACHER_ASSIGNED = "uid_m4_teacher_a";
const UID_TEACHER_UNASSIGNED = "uid_m4_teacher_b";
const UID_TEACHER_LEGACY = "uid_m4_teacher_legacy";
const UID_FEE_CLERK = "uid_m4_fee_clerk";
const UID_VIEW_ONLY = "uid_m4_view_only";
const UID_CROSS_SCHOOL = "uid_m4_cross_school";
const UID_PENDING = "uid_m4_pending";
const UID_OUTSIDER = "uid_m4_outsider";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function perms(overrides = {}, defaultLevel = "none") {
  const out = {};
  for (const k of ALL_MODULES) out[k] = defaultLevel;
  return { ...out, ...overrides };
}

function pastTs(msAgo = 15000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

let testEnv;

function dbFor(uid) {
  if (!uid) return testEnv.unauthenticatedContext().firestore();
  return testEnv.authenticatedContext(uid, { email: `${uid}@m4.test`, email_verified: true }).firestore();
}

function sampleChapters(count = 2) {
  const out = [];
  for (let i = 1; i <= count; i++) {
    out.push({
      id: `ch_${i}`,
      order: i,
      title: `Chapter ${i}`,
      topics: [`Topic ${i}.1`, `Topic ${i}.2`],
      plannedStartDate: "2026-04-01",
      plannedEndDate: "2026-04-15",
      plannedPeriods: 6,
    });
  }
  return out;
}

function validPlan(uid, {
  schoolId = SCHOOL_1,
  session = "2026-27",
  className = "5",
  subjectName = "Mathematics",
  chapters = sampleChapters(2),
  progressByChapterId = {},
  createdAt = pastTs(30000),
} = {}) {
  return {
    schoolId,
    session,
    className,
    subjectName,
    chapters,
    progressByChapterId,
    updatedByUid: uid,
    updatedByName: "Manager",
    clientEditedAtMs: 1765350000000,
    createdAt,
    updatedAt: pastTs(5000),
  };
}

function validTemplate(uid, { schoolId = SCHOOL_1, chapters = sampleChapters(2) } = {}) {
  return {
    schoolId,
    name: "Standard Class 5 Maths",
    subjectName: "Mathematics",
    description: "School reusable template",
    chapters,
    updatedByUid: uid,
    updatedByName: "Owner",
    clientEditedAtMs: 1765350000000,
    createdAt: pastTs(30000),
    updatedAt: pastTs(5000),
  };
}

function validSettings(uid, { schoolId = SCHOOL_1, slightlyBehindPct = 10, behindPct = 25 } = {}) {
  return {
    schoolId,
    slightlyBehindPct,
    behindPct,
    updatedByUid: uid,
    updatedByName: "Owner",
    clientEditedAtMs: 1765350000000,
    updatedAt: pastTs(5000),
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync(RULES_PATH, "utf8"),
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
    const ts = pastTs(60000);
    const orgRef = db.collection("organisations").doc(ORG_ID);
    await orgRef.set({ name: "Sunrise Org", ownerUid: UID_OWNER, createdAt: ts, updatedAt: ts });

    const seedMember = async (uid, role, p, extra = {}) => {
      await orgRef.collection("members").doc(uid).set({
        uid,
        name: uid,
        email: `${uid}@m4.test`,
        mobile: "",
        role,
        status: extra.status || "active",
        allSchools: extra.allSchools ?? true,
        schools: extra.schools ?? [SCHOOL_1],
        permissions: p,
        assignedClassSubjects: extra.assignedClassSubjects ?? [],
        createdAt: ts,
        updatedAt: ts,
      });
    };

    await seedMember(UID_OWNER, "OWNER", perms({}, "edit"), { allSchools: true });
    await seedMember(UID_PRINCIPAL, "ADMIN", perms({ settings: "edit", exams: "edit", timetable: "edit", teachers: "edit", marks: "edit" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_ACADEMIC_MGR, "CUSTOM", perms({ exams: "edit", timetable: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_TEACHER_ASSIGNED, "TEACHER", perms({ marks: "edit", classDiary: "edit", timetable: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_TEACHER_UNASSIGNED, "TEACHER", perms({ marks: "edit", classDiary: "edit" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_TEACHER_LEGACY, "TEACHER", perms({ marks: "edit" }), {
      allSchools: false,
      schools: [SCHOOL_1],
      assignedClassSubjects: [`${SCHOOL_1}|5|Mathematics`],
    });
    await seedMember(UID_FEE_CLERK, "FEE_CLERK", perms({ fees: "edit", cashBook: "edit", students: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_VIEW_ONLY, "VIEW_ONLY", perms({ marks: "view", exams: "view", timetable: "view", reports: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_CROSS_SCHOOL, "ADMIN", perms({ settings: "edit", exams: "edit" }), { allSchools: false, schools: [SCHOOL_2] });
    await seedMember(UID_PENDING, "ADMIN", perms({}, "edit"), { status: "pending", allSchools: true });

    await orgRef.collection("teacherScopes").doc(UID_TEACHER_ASSIGNED).set({
      uid: UID_TEACHER_ASSIGNED,
      teacherId: "t_1",
      teacherName: "Teacher A",
      assignedClassSectionSubjects: [`${SCHOOL_1}|5|A|Mathematics`, `${SCHOOL_1}|5|B|Mathematics`],
      assignedClassSubjects: [`${SCHOOL_1}|5|Mathematics`],
      classTeacherSections: [`${SCHOOL_1}|5|A`],
      updatedByUid: UID_OWNER,
      updatedAt: ts,
    });
    await orgRef.collection("teacherScopes").doc(UID_TEACHER_UNASSIGNED).set({
      uid: UID_TEACHER_UNASSIGNED,
      teacherId: "t_2",
      teacherName: "Teacher B",
      assignedClassSectionSubjects: [`${SCHOOL_1}|6|A|Science`],
      assignedClassSubjects: [`${SCHOOL_1}|6|Science`],
      classTeacherSections: [],
      updatedByUid: UID_OWNER,
      updatedAt: ts,
    });

    await orgRef.collection("curriculumPlans").doc("curr_s1_2026_27_5_maths").set(
      validPlan(UID_OWNER, { schoolId: SCHOOL_1, className: "5", subjectName: "Mathematics", createdAt: ts })
    );
    await orgRef.collection("curriculumPlans").doc("curr_s1_2026_27_6_science").set(
      validPlan(UID_OWNER, { schoolId: SCHOOL_1, className: "6", subjectName: "Science", createdAt: ts })
    );
    await orgRef.collection("curriculumTemplates").doc("tpl_1").set(
      validTemplate(UID_OWNER, { schoolId: SCHOOL_1 })
    );
    await orgRef.collection("curriculumSettings").doc(SCHOOL_1).set(
      validSettings(UID_OWNER, { schoolId: SCHOOL_1 })
    );
  });
});

test("curriculumPlans: Owner, Principal, Academic Manager can create/update/delete; >60 chapters denied", async () => {
  const col = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("curriculumPlans");

  await assertSucceeds(col(UID_OWNER).doc("curr_new_owner").set(validPlan(UID_OWNER, { className: "7", subjectName: "Hindi" })));
  await assertSucceeds(col(UID_PRINCIPAL).doc("curr_new_princ").set(validPlan(UID_PRINCIPAL, { className: "8", subjectName: "English" })));
  await assertSucceeds(col(UID_ACADEMIC_MGR).doc("curr_new_mgr").set(validPlan(UID_ACADEMIC_MGR, { className: "4", subjectName: "EVS" })));

  const existing = (await col(UID_PRINCIPAL).doc("curr_s1_2026_27_5_maths").get()).data();
  await assertSucceeds(col(UID_PRINCIPAL).doc("curr_s1_2026_27_5_maths").update({
    chapters: sampleChapters(3),
    updatedByUid: UID_PRINCIPAL,
    updatedByName: "Principal",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  }));

  await assertFails(col(UID_OWNER).doc("curr_s1_2026_27_5_maths").update({
    className: "9",
    updatedByUid: UID_OWNER,
    updatedByName: "Owner",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  }));

  await assertFails(col(UID_OWNER).doc("curr_too_big").set(validPlan(UID_OWNER, {
    className: "10",
    subjectName: "Physics",
    chapters: sampleChapters(61),
  })));

  await assertSucceeds(col(UID_PRINCIPAL).doc("curr_new_princ").delete());
  if (!existing) throw new Error("expected existing plan");
});

test("curriculumPlans: assigned teacher can get & update ONLY progressByChapterId; blocked on structure/unassigned/list/create/delete", async () => {
  const col = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("curriculumPlans");

  await assertSucceeds(col(UID_TEACHER_ASSIGNED).doc("curr_s1_2026_27_5_maths").get());
  await assertSucceeds(col(UID_TEACHER_LEGACY).doc("curr_s1_2026_27_5_maths").get());

  await assertFails(col(UID_TEACHER_ASSIGNED).doc("curr_s1_2026_27_6_science").get());
  await assertFails(col(UID_TEACHER_UNASSIGNED).doc("curr_s1_2026_27_5_maths").get());
  await assertFails(col(UID_TEACHER_ASSIGNED).where("schoolId", "==", SCHOOL_1).get());

  await assertSucceeds(col(UID_TEACHER_ASSIGNED).doc("curr_s1_2026_27_5_maths").update({
    progressByChapterId: {
      ch_1: {
        status: "COMPLETED",
        actualCompletedDate: "2026-04-12",
        completedByUid: UID_TEACHER_ASSIGNED,
        teacherNote: "Completed with revision exercises",
      },
    },
    updatedByUid: UID_TEACHER_ASSIGNED,
    updatedByName: "Teacher A",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  }));

  await assertFails(col(UID_TEACHER_ASSIGNED).doc("curr_s1_2026_27_5_maths").update({
    chapters: sampleChapters(3),
    updatedByUid: UID_TEACHER_ASSIGNED,
    updatedByName: "Teacher A",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  }));

  await assertFails(col(UID_TEACHER_UNASSIGNED).doc("curr_s1_2026_27_5_maths").update({
    progressByChapterId: { ch_1: { status: "IN_PROGRESS", actualCompletedDate: "", completedByUid: "", teacherNote: "" } },
    updatedByUid: UID_TEACHER_UNASSIGNED,
    updatedByName: "Teacher B",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  }));

  await assertFails(col(UID_TEACHER_ASSIGNED).doc("curr_teacher_create").set(validPlan(UID_TEACHER_ASSIGNED)));
  await assertFails(col(UID_TEACHER_ASSIGNED).doc("curr_s1_2026_27_5_maths").delete());
});

test("curriculumPlans: role matrix (VIEW_ONLY read-only; FEE_CLERK, CROSS_SCHOOL, PENDING, OUTSIDER, ANON denied)", async () => {
  const col = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("curriculumPlans");

  await assertSucceeds(col(UID_VIEW_ONLY).doc("curr_s1_2026_27_5_maths").get());
  await assertSucceeds(col(UID_VIEW_ONLY).where("schoolId", "==", SCHOOL_1).get());
  await assertFails(col(UID_VIEW_ONLY).doc("curr_vo_create").set(validPlan(UID_VIEW_ONLY)));
  await assertFails(col(UID_VIEW_ONLY).doc("curr_s1_2026_27_5_maths").delete());

  for (const uid of [UID_FEE_CLERK, UID_CROSS_SCHOOL, UID_PENDING, UID_OUTSIDER, null]) {
    await assertFails(col(uid).doc("curr_s1_2026_27_5_maths").get());
    await assertFails(col(uid).where("schoolId", "==", SCHOOL_1).get());
    await assertFails(col(uid).doc("curr_bad").set(validPlan(uid || "anon")));
  }

  await assertFails(
    dbFor(UID_OWNER).collection("organisations").doc(OTHER_ORG_ID).collection("curriculumPlans").doc("x").get()
  );
});

test("curriculumTemplates & curriculumSettings: manager-only writes, threshold bounds, teacher read settings", async () => {
  const tplCol = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("curriculumTemplates");
  const cfgCol = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("curriculumSettings");

  await assertSucceeds(tplCol(UID_PRINCIPAL).doc("tpl_1").get());
  await assertSucceeds(tplCol(UID_PRINCIPAL).doc("tpl_new").set(validTemplate(UID_PRINCIPAL)));
  await assertFails(tplCol(UID_PRINCIPAL).doc("tpl_big").set(validTemplate(UID_PRINCIPAL, { chapters: sampleChapters(61) })));
  await assertFails(tplCol(UID_TEACHER_ASSIGNED).doc("tpl_1").get());
  await assertFails(tplCol(UID_TEACHER_ASSIGNED).doc("tpl_t").set(validTemplate(UID_TEACHER_ASSIGNED)));
  await assertFails(tplCol(UID_CROSS_SCHOOL).doc("tpl_1").get());

  await assertSucceeds(cfgCol(UID_TEACHER_ASSIGNED).doc(SCHOOL_1).get());
  await assertSucceeds(cfgCol(UID_PRINCIPAL).doc(SCHOOL_1).set(validSettings(UID_PRINCIPAL, { slightlyBehindPct: 12, behindPct: 30 })));
  await assertFails(cfgCol(UID_PRINCIPAL).doc(SCHOOL_1).set(validSettings(UID_PRINCIPAL, { slightlyBehindPct: 30, behindPct: 20 })));
  await assertFails(cfgCol(UID_TEACHER_ASSIGNED).doc(SCHOOL_1).set(validSettings(UID_TEACHER_ASSIGNED)));
  await assertFails(cfgCol(UID_CROSS_SCHOOL).doc(SCHOOL_1).get());
});

test("teacherScopes optional assignedClassSubjects & M4 auditLog targetTypes succeed", async () => {
  const scopeRef = dbFor(UID_OWNER).collection("organisations").doc(ORG_ID).collection("teacherScopes").doc("uid_t_new");
  await assertSucceeds(scopeRef.set({
    uid: "uid_t_new",
    teacherId: "t_new",
    teacherName: "New Teacher",
    assignedClassSectionSubjects: [`${SCHOOL_1}|4|A|Hindi`],
    assignedClassSubjects: [`${SCHOOL_1}|4|Hindi`],
    classTeacherSections: [],
    updatedByUid: UID_OWNER,
    updatedAt: pastTs(3000),
  }));

  const auditRef = dbFor(UID_PRINCIPAL).collection("organisations").doc(ORG_ID).collection("auditLog").doc("aud_m4_1");
  await assertSucceeds(auditRef.set({
    actorUid: UID_PRINCIPAL,
    actorName: "Principal",
    action: "CURRICULUM_PLAN_SAVED",
    targetType: "curriculumPlan",
    targetId: "curr_s1_2026_27_5_maths",
    summary: "Saved Class 5 Mathematics curriculum plan",
    schoolId: SCHOOL_1,
    createdAt: pastTs(3000),
  }));
});
