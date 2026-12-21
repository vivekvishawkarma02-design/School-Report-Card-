/**
 * TASK RULES-SLIM: Differential Equivalence Suite for firestore.rules.
 *
 * Exercises every collection, nested subcollection, collection-group rule, and
 * cross-document batch across roles (OWNER, ADMIN_ALL, STAFF_S1_EDIT, STAFF_S1_VIEW,
 * STAFF_S2_EDIT, STAFF_NONE, TEACHER_SCOPED, TEACHER_OTHER, REMOVED, GUARDIAN,
 * OUTSIDER, ANON, APP_OWNER) and operations (get, list, create, update, delete, batch).
 *
 * Modes:
 *   WRITE_SNAPSHOT=1 FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.differential.test.js
 *     -> Captures allow/deny decisions into tests/rules-decisions.snapshot.json
 *
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.differential.test.js
 *     -> Asserts 100% identical allow/deny decision table against tests/rules-decisions.snapshot.json
 */

const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");
const { test, before, after } = require("node:test");
const { initializeTestEnvironment } = require("@firebase/rules-unit-testing");

const rulesPkgDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const firebaseCompat = require(require.resolve("firebase/compat/app", { paths: [rulesPkgDir, __dirname] })).default;
require(require.resolve("firebase/compat/firestore", { paths: [rulesPkgDir, __dirname] }));

const Timestamp = firebaseCompat.firestore.Timestamp;

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = process.env.RULES_FILE || path.join(__dirname, "firestore.rules");
const SNAPSHOT_PATH = path.join(__dirname, "tests", "rules-decisions.snapshot.json");
const WRITE_SNAPSHOT = process.env.WRITE_SNAPSHOT === "1";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const ORG_ID = "org_diff_01";
const ORG_CODE = "diff-school-01";
const SCHOOL_1 = "sch_diff_1";
const SCHOOL_2 = "sch_diff_2";

const UID_OWNER = "uid_d_owner";
const UID_ADMIN = "uid_d_admin";
const UID_S1_EDIT = "uid_d_s1_edit";
const UID_S1_VIEW = "uid_d_s1_view";
const UID_S2_EDIT = "uid_d_s2_edit";
const UID_NONE = "uid_d_none";
const UID_TEACHER_SCOPED = "uid_d_tchr_scoped";
const UID_TEACHER_OTHER = "uid_d_tchr_other";
const UID_REMOVED = "uid_d_removed";
const UID_GUARDIAN = "uid_d_guardian";
const UID_OUTSIDER = "uid_d_outsider";
const UID_INVITE_JOINER = "uid_d_inv_joiner";
const UID_GUARDIAN_NEW = "uid_d_guard_new";
const UID_APP_OWNER = "uid_d_app_owner";
const UID_SALARY_EDIT = "uid_d_sal_edit";
const UID_SALARY_VIEW = "uid_d_sal_view";
const UID_ACADEMIC_MGR = "uid_d_acad_mgr";
const UID_LIBRARIAN = "uid_d_librarian";
const UID_FEE_CLERK = "uid_d_fee_clerk";
const UID_PENDING = "uid_d_pending";
const UID_CROSS_ORG = "uid_d_cross_org";
const UID_NON_GUARDIAN = "uid_d_non_guard";
const UID_DRIVER_1 = "uid_d_driver_1";
const UID_DRIVER_2 = "uid_d_driver_2";
const UID_DRIVER_UNLINKED = "uid_d_driver_unlinked";
const OTHER_ORG_ID = "org_diff_other";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function perms(valueOrMap = "none", overrides = {}) {
  const out = {};
  if (typeof valueOrMap === "string") {
    for (const k of ALL_MODULES) out[k] = valueOrMap;
  } else {
    for (const k of ALL_MODULES) out[k] = "none";
    Object.assign(out, valueOrMap);
  }
  return { ...out, ...overrides };
}

function pastTs(msAgo = 10000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function futureTs(msAhead = 3600000) {
  return Timestamp.fromMillis(Date.now() + msAhead);
}

function memberDoc(uid, role, permissions, { allSchools = false, schools = [SCHOOL_1], status = "active", assignedClassSubjects = [] } = {}) {
  const ts = pastTs(20000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@diff.test`,
    mobile: "9000000000",
    role,
    status,
    allSchools,
    schools: allSchools ? [] : schools,
    permissions,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects,
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

let testEnv;
const recorded = {};

async function probe(caseId, fn) {
  let decision;
  try {
    await fn();
    decision = "ALLOW";
  } catch (err) {
    decision = "DENY";
  }
  recorded[caseId] = decision;
  return decision;
}

function makeContexts() {
  return {
    OWNER: testEnv.authenticatedContext(UID_OWNER, { email: "owner@diff.test", email_verified: true }).firestore(),
    ADMIN: testEnv.authenticatedContext(UID_ADMIN, { email: "admin@diff.test", email_verified: true }).firestore(),
    S1_EDIT: testEnv.authenticatedContext(UID_S1_EDIT, { email: "s1e@diff.test", email_verified: true }).firestore(),
    S1_VIEW: testEnv.authenticatedContext(UID_S1_VIEW, { email: "s1v@diff.test", email_verified: true }).firestore(),
    S2_EDIT: testEnv.authenticatedContext(UID_S2_EDIT, { email: "s2e@diff.test", email_verified: true }).firestore(),
    NONE: testEnv.authenticatedContext(UID_NONE, { email: "none@diff.test", email_verified: true }).firestore(),
    TCHR_S: testEnv.authenticatedContext(UID_TEACHER_SCOPED, { email: "ts@diff.test", email_verified: true }).firestore(),
    TCHR_O: testEnv.authenticatedContext(UID_TEACHER_OTHER, { email: "to@diff.test", email_verified: true }).firestore(),
    REMOVED: testEnv.authenticatedContext(UID_REMOVED, { email: "rem@diff.test", email_verified: true }).firestore(),
    GUARDIAN: testEnv.authenticatedContext(UID_GUARDIAN, { email: "g@diff.test", email_verified: true }).firestore(),
    OUTSIDER: testEnv.authenticatedContext(UID_OUTSIDER, { email: "out@diff.test", email_verified: true }).firestore(),
    INV_JOINER: testEnv.authenticatedContext(UID_INVITE_JOINER, { email: "invj@diff.test", email_verified: true }).firestore(),
    GUARDIAN_NEW: testEnv.authenticatedContext(UID_GUARDIAN_NEW, { email: "gn@diff.test", email_verified: true }).firestore(),
    SAL_EDIT: testEnv.authenticatedContext(UID_SALARY_EDIT, { email: "se@diff.test", email_verified: true }).firestore(),
    SAL_VIEW: testEnv.authenticatedContext(UID_SALARY_VIEW, { email: "sv@diff.test", email_verified: true }).firestore(),
    ACADEMIC_MGR: testEnv.authenticatedContext(UID_ACADEMIC_MGR, { email: "am@diff.test", email_verified: true }).firestore(),
    LIBRARIAN: testEnv.authenticatedContext(UID_LIBRARIAN, { email: "lib@diff.test", email_verified: true }).firestore(),
    FEE_CLERK: testEnv.authenticatedContext(UID_FEE_CLERK, { email: "fc@diff.test", email_verified: true }).firestore(),
    PENDING: testEnv.authenticatedContext(UID_PENDING, { email: "pend@diff.test", email_verified: true }).firestore(),
    CROSS_ORG: testEnv.authenticatedContext(UID_CROSS_ORG, { email: "xorg@diff.test", email_verified: true }).firestore(),
    NON_GUARDIAN: testEnv.authenticatedContext(UID_NON_GUARDIAN, { email: "ng@diff.test", email_verified: true }).firestore(),
    DRIVER_1: testEnv.authenticatedContext(UID_DRIVER_1, { email: "drv1@diff.test", email_verified: true }).firestore(),
    DRIVER_2: testEnv.authenticatedContext(UID_DRIVER_2, { email: "drv2@diff.test", email_verified: true }).firestore(),
    DRIVER_UNLINKED: testEnv.authenticatedContext(UID_DRIVER_UNLINKED, { email: "drvu@diff.test", email_verified: true }).firestore(),
    APP_OWNER: testEnv.authenticatedContext(UID_APP_OWNER, { email: "vivekvishawkarma02@gmail.com", email_verified: true }).firestore(),
    ANON: testEnv.unauthenticatedContext().firestore(),
  };
}

async function seedWorld() {
  await testEnv.clearFirestore();
  const ts = pastTs(30000);
  const todayIso = new Date().toISOString().slice(0, 10);
  const todayEpoch = Math.floor(Date.now() / 86400000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const orgRef = db.doc(`organisations/${ORG_ID}`);

    await db.doc(`orgCodes/${ORG_CODE}`).set({
      orgId: ORG_ID,
      name: "Diff School",
      ownerUid: UID_OWNER,
      createdAt: ts,
    });
    await orgRef.set({
      name: "Diff School",
      code: ORG_CODE,
      ownerUid: UID_OWNER,
      contactMobile: "9000000001",
      contactEmail: "owner@diff.test",
      settings: {
        currentSession: "2026-2027",
        sessionsCsv: "2026-2027",
        passPercent: 33,
        showPhotoAndAdmOnAnnual: false,
        showClassRank: true,
        lastBackupEpochMs: 0,
      },
      createdAt: ts,
      updatedAt: ts,
    });

    await orgRef.collection("members").doc(UID_OWNER).set(memberDoc(UID_OWNER, "OWNER", perms("edit", { resultAnalysis: "view" }), { allSchools: true }));
    await orgRef.collection("members").doc(UID_ADMIN).set(memberDoc(UID_ADMIN, "ADMIN", perms("edit", { salary: "none", resultAnalysis: "view" }), { allSchools: true }));
    await orgRef.collection("members").doc(UID_S1_EDIT).set(memberDoc(UID_S1_EDIT, "OFFICE_OPERATOR", perms("edit", { salary: "none" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_S1_VIEW).set(memberDoc(UID_S1_VIEW, "OFFICE_OPERATOR", perms("view", { salary: "none" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_S2_EDIT).set(memberDoc(UID_S2_EDIT, "OFFICE_OPERATOR", perms("edit", { salary: "none" }), { schools: [SCHOOL_2] }));
    await orgRef.collection("members").doc(UID_NONE).set(memberDoc(UID_NONE, "OFFICE_OPERATOR", perms("none"), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_TEACHER_SCOPED).set(memberDoc(
      UID_TEACHER_SCOPED,
      "TEACHER",
      perms({ marks: "edit", coScholastic: "edit", attendance: "view", classDiary: "edit", studentRemarks: "edit", resultAnalysis: "view" }),
      { schools: [SCHOOL_1], assignedClassSubjects: [`${SCHOOL_1}|5|Maths`] }
    ));
    await orgRef.collection("members").doc(UID_TEACHER_OTHER).set(memberDoc(
      UID_TEACHER_OTHER,
      "TEACHER",
      perms({ marks: "edit", coScholastic: "edit", attendance: "view", classDiary: "view", studentRemarks: "view", resultAnalysis: "view" }),
      { schools: [SCHOOL_1] }
    ));
    await orgRef.collection("members").doc(UID_REMOVED).set(memberDoc(UID_REMOVED, "OWNER", perms("edit"), { allSchools: true, status: "removed" }));
    await orgRef.collection("members").doc(UID_SALARY_EDIT).set(memberDoc(UID_SALARY_EDIT, "OFFICE_OPERATOR", perms({ salary: "edit" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_SALARY_VIEW).set(memberDoc(UID_SALARY_VIEW, "OFFICE_OPERATOR", perms({ salary: "view" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_ACADEMIC_MGR).set(memberDoc(UID_ACADEMIC_MGR, "CUSTOM", perms({ exams: "edit", timetable: "view" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_LIBRARIAN).set(memberDoc(UID_LIBRARIAN, "OFFICE_OPERATOR", perms({ stock: "edit" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_FEE_CLERK).set(memberDoc(UID_FEE_CLERK, "OFFICE_OPERATOR", perms({ fees: "edit", cashBook: "edit" }), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc(UID_PENDING).set(memberDoc(UID_PENDING, "ADMIN", perms("edit"), { allSchools: true, status: "pending" }));

    const otherOrgRef = db.doc(`organisations/${OTHER_ORG_ID}`);
    await otherOrgRef.set({
      name: "Other Org", code: "other-org-01", ownerUid: UID_CROSS_ORG, contactMobile: "9000000002", contactEmail: "xorg@diff.test",
      settings: { currentSession: "2026-2027", sessionsCsv: "2026-2027", passPercent: 33, showPhotoAndAdmOnAnnual: false, showClassRank: true, lastBackupEpochMs: 0 },
      createdAt: ts, updatedAt: ts,
    });
    await otherOrgRef.collection("members").doc(UID_CROSS_ORG).set(memberDoc(UID_CROSS_ORG, "OWNER", perms("edit"), { allSchools: true }));

    await orgRef.collection("teacherScopes").doc(UID_TEACHER_SCOPED).set({
      uid: UID_TEACHER_SCOPED,
      teacherId: "tchr_scoped",
      teacherName: "Scoped Teacher",
      assignedClassSectionSubjects: [`${SCHOOL_1}|5|A|Maths`],
      classTeacherSections: [`${SCHOOL_1}|5|A`],
      updatedByUid: UID_OWNER,
      updatedAt: ts,
    });
    await orgRef.collection("teacherScopes").doc(UID_TEACHER_OTHER).set({
      uid: UID_TEACHER_OTHER,
      teacherId: "tchr_other",
      teacherName: "Other Teacher",
      assignedClassSectionSubjects: [`${SCHOOL_1}|6|B|Hindi`],
      classTeacherSections: [`${SCHOOL_1}|6|B`],
      updatedByUid: UID_OWNER,
      updatedAt: ts,
    });

    await orgRef.collection("schools").doc(SCHOOL_1).set({
      schoolKey: SCHOOL_1,
      name: "Main Campus",
      address: "Road 1",
      mobile: "90000",
      email: "s1@diff.test",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      openExamsForTeachers: ["UT1", "HALF_YEARLY"],
      createdAt: ts,
      updatedAt: ts,
    });
    await orgRef.collection("schools").doc(SCHOOL_2).set({
      schoolKey: SCHOOL_2,
      name: "Second Campus",
      address: "Road 2",
      mobile: "90001",
      email: "s2@diff.test",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });

    // Seed school subcollections
    const s1Ref = orgRef.collection("schools").doc(SCHOOL_1);
    await s1Ref.collection("students").doc("stu_1").set({
      schoolId: SCHOOL_1, classId: "c5", session: "2026-2027", admNo: "A1", name: "Aarav",
      fatherName: "F", motherName: "M", dob: "2015-01-01", mobile: "9000000000", address: "Addr",
      photoBase64: "", className: "5", section: "A", rollNo: 1, sample: false, createdAt: ts, updatedAt: ts,
    });
    await s1Ref.collection("students").doc("stu_del").set({
      schoolId: SCHOOL_1, classId: "c5", session: "2026-2027", admNo: "A2", name: "Del",
      fatherName: "F", motherName: "M", dob: "2015-01-01", mobile: "9000000000", address: "Addr",
      photoBase64: "", className: "5", section: "A", rollNo: 2, sample: false, createdAt: ts, updatedAt: ts,
    });
    await s1Ref.collection("marks").doc("mrk_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_UT",
      rawValue: "18", updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await s1Ref.collection("marks").doc("mrk_sci").set({
      studentId: "stu_1", schoolId: SCHOOL_1, className: "5", subjectName: "Science", componentKey: "T1_UT",
      rawValue: "16", updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await s1Ref.collection("markEditLogs").doc("mlog_1").set({
      markDocId: "mrk_1", studentId: "stu_1", studentName: "Aarav", schoolId: SCHOOL_1,
      className: "5", subjectName: "Maths", componentKey: "T1_UT", oldValue: "17", newValue: "18",
      editorUid: UID_OWNER, editorName: "Owner", clientEditedAtMs: 1000, createdAt: ts,
    });
    await s1Ref.collection("coScholastic").doc("co_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, areaCode: "ART", grade: "A",
      updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await s1Ref.collection("termInfo").doc("ti_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, daysPresent: 80, workingDays: 90,
      remarks: "Good", promotedTo: "", reportDate: "2026-10-01", updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });

    // Org-level core docs
    await db.doc(`users/${UID_OWNER}`).set({ uid: UID_OWNER, name: "Owner", email: "owner@diff.test", memberships: [], pendingRequests: [], createdAt: ts, updatedAt: ts });
    await db.doc(`users/${UID_S1_EDIT}`).set({ uid: UID_S1_EDIT, name: "S1E", email: "s1e@diff.test", memberships: [], pendingRequests: [], createdAt: ts, updatedAt: ts });
    await orgRef.collection("members").doc("mem_upd_1").set(memberDoc("mem_upd_1", "TEACHER", perms("none"), { schools: [SCHOOL_1] }));
    await orgRef.collection("members").doc("mem_del_1").set(memberDoc("mem_del_1", "TEACHER", perms("none"), { schools: [SCHOOL_1] }));
    await orgRef.collection("joinRequests").doc("req_1").set({
      uid: "req_1", name: "Req", email: "r@diff.test", message: "Hi", requestedRole: "TEACHER", status: "pending", createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("inviteCodes").doc("INV001").set({
      code: "INV001", orgId: ORG_ID, orgName: "Diff School", presetRole: "TEACHER", allSchools: false,
      schools: [SCHOOL_1], permissions: perms("none"), createdByUid: UID_OWNER, expiresAt: futureTs(), usedByUid: "", createdAt: ts,
    });
    await orgRef.collection("savedRoles").doc("role_1").set({
      name: "Clerk", permissions: perms("view"), createdByUid: UID_OWNER, updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("auditLog").doc("aud_1").set({
      actorUid: UID_OWNER, actorName: "Owner", action: "INIT", targetType: "student", targetId: "stu_1", summary: "Init", createdAt: ts,
    });
    await orgRef.collection("deletedUsers").doc("del_u1").set({ uid: "del_u1", deletedAt: ts });

    // Teachers & timetable & attendance
    await orgRef.collection("teachers").doc("tchr_scoped").set({
      name: "Scoped", mobile: "900", email: "ts@diff.test", photoBase64: "", subjects: ["Maths"], schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: UID_TEACHER_SCOPED, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("teachers").doc(`tchr_member_${UID_TEACHER_OTHER}`).set({
      name: "Other", mobile: "901", email: "to@diff.test", photoBase64: "", subjects: ["Hindi"], schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: UID_TEACHER_OTHER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("periodStructures").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("classAssignments").doc("ca_1").set({
      schoolId: SCHOOL_1, className: "5", section: "A", classTeacherId: "tchr_scoped", subjectAssignments: [], updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("subjectRules").doc("sr_1").set({
      schoolId: SCHOOL_1, subjectName: "Maths", preferredTimeOfDay: "MORNING", allowDoublePeriod: false, maxOncePerDay: true, updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("timetableCells").doc("tt_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", day: "MON", slotId: "p1",
      subjectName: "Maths", teacherId: "tchr_scoped", teacherName: "Scoped", locked: false,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("timetableLayouts").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] }, updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("teacherLeaves").doc("lv_1").set({
      teacherId: "tchr_scoped", teacherName: "Scoped", startDate: todayIso, endDate: todayIso, reasonType: "SICK", reasonNote: "Fever",
      halfDay: false, halfDaySlotIds: [], status: "PENDING", requestedByUid: UID_TEACHER_SCOPED, requestedByName: "Scoped",
      approvedByUid: "", approvedByName: "", approvedAtMs: 0, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("substitutions").doc("sub_1").set({
      date: todayIso, day: "MON", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", slotId: "p1", slotLabel: "P1",
      startMinutes: 480, endMinutes: 520, subjectName: "Maths", absentTeacherId: "tchr_scoped", absentTeacherName: "S", leaveId: "",
      substituteTeacherId: "tchr_other", substituteTeacherName: "O", overrideUsed: false, overrideReason: "",
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("timetableUndoSnapshots").doc("undo_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", scopeLabel: "All", classNameFilter: "", sectionFilter: "", seedUsed: 1,
      previousCells: [], affectedCellIds: [], createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("teacherAttendance").doc("ta_1").set({
      date: todayIso, schoolId: SCHOOL_1, teacherId: "tchr_scoped", teacherName: "S", status: "PRESENT", note: "", linkedLeaveId: "",
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolCalendars").doc("cal_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", workingDays: ["MON"], holidays: [], halfWorkingDays: [], workingDayExceptions: [],
      term1StartDate: "2026-04-01", term1EndDate: "2026-09-30", term2StartDate: "2026-10-01", term2EndDate: "2027-03-31",
      updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentAttendance").doc("sa_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso, dateEpochDay: todayEpoch,
      entries: { stu_1: "P" }, presentCount: 1, absentCount: 0, leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentAttendanceEditLogs").doc("sal_1").set({
      attendanceDocId: "sa_1", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso,
      editorUid: UID_OWNER, editorName: "Owner", summary: "Marked", changes: [{ id: "stu_1" }], clientEditedAtMs: 1000, createdAt: ts,
    });

    // Fees, certificates, cashbook, enquiry, exams, stock, transport
    await orgRef.collection("feeStructures").doc("fs_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", monthOrder: ["APR"], chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
      tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [], frozenPastCellAmountsByClass: {},
      maxConcessionPercentWithoutAdminApproval: 20, messageTemplates: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentFeeOverrides").doc("fo_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", cellOverrides: {}, remark: "Disc",
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("feeReceipts").doc("rcpt_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", receiptNumber: "R001", deviceNodeCode: "D1", sequenceNo: 1, receiptDateIso: todayIso,
      studentId: "stu_1", studentName: "Aarav", studentAdmNo: "A1", fatherName: "F", className: "5", section: "A", rollNo: 1,
      lineItems: [{ id: "l1" }], totalBeforeConcession: 1000, concessionMode: "NONE", concessionScope: "WHOLE_RECEIPT",
      concessionTargetLineId: "", concessionInputValue: 0, concessionAmount: 0, concessionRemark: "",
      concessionGivenByUid: "", concessionGivenByName: "", concessionApprovedByAdminUid: "", concessionApprovedByAdminName: "",
      netPayableAmount: 1000, amountPaid: 1000, balanceDueOnReceipt: 0, paymentMode: "CASH", paymentNote: "",
      status: "ISSUED", receivedByUid: UID_OWNER, receivedByName: "Owner", issuedAtMs: 1000,
      cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("feeMessageSentLogs").doc("fms_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", className: "5", section: "A",
      guardianName: "F", normalizedMobile: "9000", messageType: "FEE_DUE_REMINDER", contextKey: "APR",
      messageText: "Pay due", channel: "WHATSAPP", sentByUid: UID_OWNER, sentByName: "Owner", sentAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolNotices").doc("not_1").set({
      schoolId: SCHOOL_1, title: "Holiday", bodyText: "Closed", noticeDateIso: todayIso,
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolCertificates").doc("cert_tc").set({
      schoolId: SCHOOL_1, session: "2026-2027", certificateType: "TC", certificateNumber: "TC01", deviceNodeCode: "D1", sequenceNo: 1,
      issueDateIso: todayIso, studentId: "stu_1", studentName: "Aarav", studentAdmNo: "A1", fatherName: "F", motherName: "M", dob: "2015-01-01",
      className: "5", section: "A", rollNo: 1, admissionDate: "2024-04-01", address: "Addr",
      reasonForLeaving: "Transfer", lastAttendanceDateIso: todayIso, conduct: "Good", promotionStatus: "Promoted", feeDuesStatus: "Cleared", remarks: "",
      status: "ISSUED", issuedByUid: UID_OWNER, issuedByName: "Owner", issuedAtMs: 1000,
      cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", reissuedFromCertId: "", reissuedFromCertNumber: "",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolCertificates").doc("cert_bon").set({
      schoolId: SCHOOL_1, session: "2026-2027", certificateType: "BONAFIDE", certificateNumber: "BN01", deviceNodeCode: "D1", sequenceNo: 1,
      issueDateIso: todayIso, studentId: "stu_1", studentName: "Aarav", studentAdmNo: "A1", fatherName: "F", motherName: "M", dob: "2015-01-01",
      className: "5", section: "A", rollNo: 1, admissionDate: "2024-04-01", address: "Addr",
      reasonForLeaving: "", lastAttendanceDateIso: todayIso, conduct: "Good", promotionStatus: "", feeDuesStatus: "", remarks: "",
      status: "ISSUED", issuedByUid: UID_OWNER, issuedByName: "Owner", issuedAtMs: 1000,
      cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "", reissuedFromCertId: "", reissuedFromCertNumber: "",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookSettings").doc(`cbset_${SCHOOL_1}`).set({
      schoolId: SCHOOL_1, expenseCategories: ["Stationery"], otherIncomeCategories: ["Misc"],
      expenseApprovalLimitRs: 5000, defaultOpeningBalanceRs: 0,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookEntries").doc("cb_gen").set({
      schoolId: SCHOOL_1, dateIso: todayIso, entryType: "EXPENSE", category: "Stationery", amount: 500, paymentMode: "CASH",
      note: "Pens", billPhotoBase64: "", status: "ACTIVE", approvedByAdminUid: "", approvedByAdminName: "", approvalNote: "",
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, updatedByUid: UID_OWNER, updatedByName: "Owner",
      lastEditReason: "", clientEditedAtMs: 1000, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookEntries").doc("cb_trp").set({
      schoolId: SCHOOL_1, dateIso: todayIso, entryType: "EXPENSE", category: "Fuel", amount: 500, paymentMode: "CASH",
      note: "Diesel", billPhotoBase64: "", status: "ACTIVE", approvedByAdminUid: "", approvedByAdminName: "", approvalNote: "",
      sourceModule: "TRANSPORT", transportRouteId: "rt_1", vehicleNumber: "UP32", transportCategory: "FUEL",
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, updatedByUid: UID_OWNER, updatedByName: "Owner",
      lastEditReason: "", clientEditedAtMs: 1000, cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookDayClosings").doc("cbd_1").set({
      schoolId: SCHOOL_1, dateIso: todayIso, openingCashBalance: 1000, cashInTotal: 500, cashOutTotal: 200,
      expectedClosingCash: 1300, countedCash: 1300, cashDifference: 0, nonCashInTotal: 0, nonCashOutTotal: 0, note: "",
      closedByUid: UID_OWNER, closedByName: "Owner", closedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookAuditLogs").doc("cbal_trp").set({
      schoolId: SCHOOL_1, action: "CREATE", targetId: "cb_trp", dateIso: todayIso, amount: 500, reason: "", summary: "Fuel",
      actorUid: UID_OWNER, actorName: "Owner", sourceModule: "TRANSPORT", clientCreatedAtMs: 1000, createdAt: ts,
    });
    await orgRef.collection("enquirySettings").doc("enqs_1").set({
      schoolId: SCHOOL_1, sources: ["Walk-in"], whatsappTemplate: "Hello {name}",
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("admissionEnquiries").doc("enq_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", childName: "Riya", classWanted: "1", guardianName: "Raj", mobile: "900",
      source: "Walk-in", notes: "", enquiryDateIso: todayIso, nextFollowUpDateIso: todayIso, status: "NEW", lostReason: "",
      convertedStudentDocId: "", convertedStudentAdmNo: "", convertedAtMs: 0,
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("examSchedules").doc("ex_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", examType: "UT_I", title: "UT 1", entries: [],
      withholdAdmitCardAboveDuesRs: 0, admitCardOverrideStudentIds: [], admitCardInstructions: "",
      createdByUid: UID_OWNER, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("examInvigilatorDuties").doc("duty_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", examTitle: "UT 1", dateIso: todayIso,
      startTime: "09:00", endTime: "11:00", roomId: "rm_1", roomName: "R1", teacherId: "tchr_scoped",
      teacherUid: UID_TEACHER_SCOPED, teacherName: "Scoped", assignedManually: true,
      updatedByUid: UID_OWNER, clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("transportRoutes").doc("rt_1").set({
      schoolId: SCHOOL_1, routeName: "North", vehicleNumber: "UP32", vehicleType: "BUS", seatCapacity: 40,
      driverName: "Ram", driverPhone: "900", monthlyFeeRs: 1000, stops: [], active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("transportSettings").doc("tset_1").set({
      schoolId: SCHOOL_1, expenseCategories: ["Fuel"], updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("examRooms").doc("rm_1").set({
      schoolId: SCHOOL_1, roomName: "Room 1", capacity: 30, active: true, updatedByUid: UID_OWNER, clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("examSeatings").doc("seat_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", allocationMode: "BY_ROLL_NUMBER",
      includedClasses: ["5"], roomIds: ["rm_1"], allocations: [], unallocatedStudentIds: [],
      updatedByUid: UID_OWNER, clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("transportVehicleDocuments").doc("tvd_1").set({
      schoolId: SCHOOL_1, routeId: "rt_1", vehicleNumber: "UP32", docType: "INSURANCE", documentNumber: "INS1",
      expiryDateIso: todayIso, photoBase64: "", note: "", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("feeAuditLogs").doc("fal_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", action: "ISSUE", targetId: "rcpt_1", studentId: "stu_1", studentName: "Aarav",
      summary: "Issued", actorUid: UID_OWNER, actorName: "Owner", clientCreatedAtMs: 1000, createdAt: ts,
    });
    await orgRef.collection("stockTransactions").doc("stk_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", itemId: "itm_1", itemName: "Tie", txType: "STOCK_IN", dateIso: todayIso,
      quantityDelta: 10, unitCostRs: 50, totalCostRs: 500, supplier: "ABC", reason: "",
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, createdAt: ts,
    });

    // Salary
    await orgRef.collection("salaryRuleConfigs").doc("salcfg_1").set({
      schoolId: SCHOOL_1, perDayBasis: "FIXED_30_DAYS", freeLeavesPerMonth: 1, halfDayAbsenceWeight: 0.5,
      halfDayConsumesFreeLeave: true, lateDaysPerHalfDayPenalty: 3, fixedPerAbsentDayDeductionRs: 0,
      defaultAllowances: [], defaultDeductions: [], allowTeachersToViewOwnSlips: false,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("staffSalaryProfiles").doc("salprof_1").set({
      staffId: "tchr_scoped", staffName: "Scoped", designation: "Teacher", isTeachingStaff: true,
      linkedMemberUid: UID_TEACHER_SCOPED, joiningDateIso: "2024-04-01", allSchools: false, schoolIds: [SCHOOL_1], primarySchoolId: SCHOOL_1,
      basicMonthlySalaryRs: 20000, allowances: [], fixedDeductions: [], active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("salaryMonthlyRecords").doc("salrec_1").set({
      schoolId: SCHOOL_1, yearMonth: "2026-12", staffId: "tchr_scoped", staffName: "Scoped", designation: "Teacher",
      staffUid: UID_TEACHER_SCOPED, joiningDateIso: "2024-04-01",
      workingDaysInMonth: 26, presentDays: 25, absentDays: 1, onLeaveDays: 0, halfDays: 0, lateDays: 0,
      freeLeavesApplied: 1, unpaidAbsenceDays: 0, perDayRateRs: 667,
      basicSalaryRs: 20000, allowances: [], totalAllowancesRs: 0, grossEarningsRs: 20000,
      attendanceDeductionRs: 0, fixedDeductions: [], totalFixedDeductionsRs: 0,
      advanceDeductionRs: 0, linkedAdvanceIds: [], manualAdjustmentRs: 0, adjustmentRemark: "",
      netPayableRs: 20000, status: "PENDING", paidDateIso: "", paymentMode: "CASH", paymentReference: "",
      teacherSelfViewEnabled: true, lastLockOverrideReason: "",
      updatedByUid: UID_OWNER, clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("staffSalaryAdvances").doc("saladv_1").set({
      schoolId: SCHOOL_1, staffId: "tchr_scoped", staffName: "Scoped", staffUid: UID_TEACHER_SCOPED, advanceDateIso: todayIso,
      principalAmountRs: 5000, monthlyInstalmentRs: 1000, repaidAmountRs: 0, repayments: [], paymentMode: "CASH", note: "",
      status: "ACTIVE", createdByUid: UID_OWNER, createdByName: "Owner", updatedByUid: UID_OWNER, clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("salaryMonthLocks").doc(`sallock_${SCHOOL_1}_2026-11`).set({
      schoolId: SCHOOL_1, yearMonth: "2026-11", locked: true, lockedByUid: UID_OWNER, lockedByName: "Owner", lockedAtMs: 1000,
      note: "", updatedByUid: UID_OWNER, clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("salaryAuditLogs").doc("salaud_1").set({
      schoolId: SCHOOL_1, yearMonth: "2026-12", staffId: "tchr_scoped", staffName: "Scoped", action: "CALC",
      reason: "", summary: "Calculated", amountRs: 20000, actorUid: UID_OWNER, actorName: "Owner", clientCreatedAtMs: 1000, createdAt: ts,
    });

    // Session & promotion, bulk import, backup
    await orgRef.collection("schoolClassOrders").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, orderedClassNames: ["5"], updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("sessionTransitions").doc("tr_1").set({
      schoolId: SCHOOL_1, fromSession: "2025-2026", toSession: "2026-2027", startDateIso: "2026-04-01", endDateIso: "2027-03-31",
      status: "COMPLETED", copyOptions: {}, totalStudentsEvaluated: 1, promotedCount: 1, gracePromotedCount: 0, detainedCount: 0,
      leftCount: 0, passedOutCount: 0, totalDuesCarriedForwardRs: 0, totalBatches: 1, completedBatches: 1,
      createdStudentDocIds: [], createdFeeOverrideDocIds: [], createdPromotionRecordIds: [],
      createdFeeStructureDocId: "", createdCalendarDocId: "", previousCurrentSession: "2025-2026", previousSessionsCsv: "2025-2026",
      appliedByUid: UID_OWNER, appliedByName: "Owner", appliedAtMs: 1000, undoExpiresAtMs: 2000,
      undoneByUid: "", undoneByName: "", undoneAtMs: 0, updatedAt: ts,
    });
    await orgRef.collection("promotionRecords").doc("pr_1").set({
      schoolId: SCHOOL_1, transitionId: "tr_1", fromSession: "2025-2026", toSession: "2026-2027",
      oldStudentDocId: "stu_1", newStudentDocId: "stu_1", admNo: "A1", studentName: "Aarav", fatherName: "F", mobile: "900",
      fromClassName: "4", fromSection: "A", fromRollNo: 1, toClassName: "5", toSection: "A", toRollNo: 1,
      annualPercent: 85, annualResultStatus: "PASS", decision: "PROMOTED", isAlumni: false,
      graceRemark: "", graceApprovedByUid: "", graceApprovedByName: "", carriedForwardDueRs: 0,
      confirmedByUid: UID_OWNER, confirmedByName: "Owner", confirmedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("bulkImportLogs").doc("bi_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", fileName: "students.csv", totalRows: 10, addedCount: 10, updatedCount: 0,
      skippedCount: 0, errorCount: 0, updateMatchingEnabled: false, actorUid: UID_OWNER, actorName: "Owner", importedAtMs: 1000, createdAt: ts,
    });
    await orgRef.collection("backupExportLogs").doc("be_1").set({
      scope: "SCHOOL", schoolId: SCHOOL_1, fileName: "bak.zip", includedSalaryCsv: false, studentCount: 10, receiptCount: 5,
      actorUid: UID_OWNER, actorName: "Owner", actorRole: "OWNER", exportedAtMs: 1000, createdAt: ts,
    });

    // Phase 18 & 19: Class Diary, Birthdays, Remarks, Meetings, Gate, Signatures, Marksheet Register, Plan, Parent Bridge
    await orgRef.collection("classDiaryEntries").doc("cd_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths",
      classwork: "Ex 1", homework: "Ex 2", note: "", photoBase64: "",
      authorUid: UID_TEACHER_SCOPED, authorName: "Scoped", createdAtMs: 1000,
      updatedByUid: UID_TEACHER_SCOPED, updatedByName: "Scoped", updatedAtMs: 1000, editHistory: [], createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("classDiaryHistory").doc("cdh_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", entryId: "cd_1", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths",
      action: "CREATED", classwork: "Ex 1", homework: "Ex 2", note: "", previousClasswork: "", previousHomework: "", previousNote: "",
      actorUid: UID_TEACHER_SCOPED, actorName: "Scoped", timestampMs: 1000, createdAt: ts,
    });
    await orgRef.collection("schoolBirthdayConfigs").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, birthdayWishesEnabled: true, wishTemplateEn: "Happy Birthday {name}", wishTemplateHi: "Janmdin {name}",
      excludedStudentKeys: [], excludedTeacherIds: [], staffDobByTeacherId: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("birthdayWishes").doc("bw_1").set({
      schoolId: SCHOOL_1, personType: "STUDENT", personId: "stu_1", personName: "Aarav",
      celebrationDateIso: todayIso, celebrationYear: 2026, wishedByUid: UID_OWNER, wishedByName: "Owner",
      wishedAtMs: 1000, channel: "WHATSAPP", updatedAt: ts,
    });
    await orgRef.collection("studentRemarks").doc("rem_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentAdmNo: "A1", studentName: "Aarav",
      className: "5", section: "A", rollNo: 1, dateIso: todayIso, category: "Discipline", note: "Neat work",
      followUpDateIso: "", followUpCompleted: false, followUpCompletedNote: "",
      status: "ACTIVE", cancelledReason: "", cancelledByUid: "", cancelledByName: "", cancelledAtMs: 0,
      authorUid: UID_OWNER, authorName: "Owner", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentRemarkCategories").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, categories: ["Discipline"], hideSummaryPdfFromNonAdmins: false,
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("parentMeetings").doc("pm_class").set({
      schoolId: SCHOOL_1, session: "2026-2027", title: "PTM", dateIso: todayIso, timeLabel: "10:00 AM",
      className: "5", section: "A", agenda: "Progress", entries: [],
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("parentMeetings").doc("pm_all").set({
      schoolId: SCHOOL_1, session: "2026-2027", title: "General PTM", dateIso: todayIso, timeLabel: "10:00 AM",
      className: "ALL", section: "ALL", agenda: "Annual", entries: [],
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentAuthorizedPickups").doc("pk_1").set({
      schoolId: SCHOOL_1, studentId: "stu_1", studentAdmNo: "A1", studentName: "Aarav", className: "5", section: "A",
      personName: "Father", relation: "Father", mobile: "900", photoBase64: "",
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("gatePasses").doc("gp_1").set({
      passNumber: "GP01", schoolId: SCHOOL_1, session: "2026-2027", dateIso: todayIso, leaveTime: "12:00",
      studentId: "stu_1", studentAdmNo: "A1", studentName: "Aarav", className: "5", section: "A", rollNo: 1,
      reason: "Fever", pickupPersonId: "pk_1", pickupPersonName: "Father", pickupRelation: "Father", pickupMobile: "900",
      isOneTimePickup: false, oneTimeNote: "", guardianPhoneConfirmed: true,
      approvedByUid: UID_OWNER, approvedByName: "Owner", markedHalfDayAttendance: false, attendanceNote: "",
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("visitorEntries").doc("vis_1").set({
      schoolId: SCHOOL_1, dateIso: todayIso, visitorName: "Ramesh", mobile: "900", purpose: "Fee enquiry", whomToMeet: "Principal",
      timeIn: "10:00", timeOut: "", status: "IN", photoBase64: "",
      recordedByUid: UID_OWNER, recordedByName: "Owner", signedOutByUid: "", signedOutByName: "",
      createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolSignatures").doc("sig_1").set({
      schoolId: SCHOOL_1, slot: "PRINCIPAL", label: "Principal", teacherId: "",
      imageBase64: "AAAAAAAAAAAAAAAA", widthPx: 200, heightPx: 80, effectiveFrom: todayIso,
      active: true, createdBy: UID_OWNER, createdAt: ts,
    });
    await orgRef.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, configJson: "{}", updatedBy: UID_OWNER, updatedAt: ts,
    });
    await orgRef.collection("marksheetCounters").doc("mc_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", lastSequenceNo: 1, updatedAt: ts,
    });
    await orgRef.collection("marksheetRegisters").doc("mr_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", studentAdmNo: "A1",
      fatherName: "F", motherName: "M", className: "5", section: "A", rollNo: 1,
      examsCovered: ["UT1"], examScopeKey: "UT1", templateLabel: "Standard",
      subjectsSnapshot: [], marksHash: "hash1", totalObtained: 80, totalMax: 100, percentage: 80, grade: "A", resultStatus: "PASS",
      serial: "MS-0001", sequenceNo: 1, status: "ISSUED", issuedAtMs: 1000, issuedByUid: UID_OWNER, issuedByName: "Owner",
      cancelReason: "", cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "",
      replacedBySerial: "", replacesSerial: "", reprintCount: 0, lastReprintedAtMs: 0, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("subscription").doc("current").set({
      planId: "aarambh", state: "TRIAL_7D", activeChildCount: 1, countedAtMs: 1000,
      trialEndsAtMs: Date.now() + 86400000, createdAt: ts, updatedAt: ts,
    });

    // C1 Parent Bridge
    const childBase = {
      schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
      childName: "Aarav", className: "5", section: "A", rollNo: 1,
      updatedAtMs: Date.now() - 5000, summaryHash: "0123456789abcdef", truncated: false,
      attendance: {}, fees: {}, results: [], notices: [], diary: [],
    };
    await orgRef.collection("childSummaries").doc("ch_active").set({
      ...childBase, childKey: "ch_active", status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [UID_GUARDIAN],
    });
    await orgRef.collection("childSummaries").doc("ch_left_valid").set({
      ...childBase, childKey: "ch_left_valid", status: "LEFT", readOnlyUntilMs: Date.now() + 86400000, guardianUids: [UID_GUARDIAN],
    });
    await orgRef.collection("childSummaries").doc("ch_left_exp").set({
      ...childBase, childKey: "ch_left_exp", status: "LEFT", readOnlyUntilMs: Date.now() - 1000, guardianUids: [UID_GUARDIAN],
    });
    await orgRef.collection("parentLinkCodes").doc("ABCD2345").set({
      code: "ABCD2345", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_active",
      expiresAtMs: Date.now() + 86400000, usesLeft: 3, maxUses: 4, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("studentInfo").doc("stu_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1,
      identityIds: { gender: "MALE", aadhaarLast4: "4321", aadhaarOnFile: true, motherTongue: "Hindi" },
      categoryFacilities: { socialCategory: "GENERAL" },
      addressLocation: { district: "Jaipur", pincode: "302001" },
      updatedByUid: UID_OWNER, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });

    // TASK 1-G-B: Universal Stock + Student Document Tracker (M10)
    await orgRef.collection("stockCategories").doc("scat_1").set({
      schoolId: SCHOOL_1, name: "Uniforms", sortOrder: 1, active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockItems").doc("sitm_1").set({
      schoolId: SCHOOL_1, categoryId: "scat_1", name: "Blazer", unit: "pcs",
      sellingPricePaise: 120000, defaultCostPaise: 80000, lowStockThreshold: 5,
      trackBySize: false, variants: [], feeLinkEnabled: true, feeHeadId: "",
      legacyCatalogueItemId: "", active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockSuppliers").doc("ssup_1").set({
      schoolId: SCHOOL_1, name: "Apex Traders", phone: "9000011111", notes: "", active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockSettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, allowNegativeStock: false, defaultLowStockThreshold: 5,
      customUnits: ["pcs", "set"],
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockTransfers").doc("sxfer_1").set({
      fromSchoolId: SCHOOL_1, toSchoolId: SCHOOL_2, itemId: "sitm_1", itemName: "Blazer",
      variantKey: "", variantLabel: "", quantity: 4, status: "PENDING",
      transferGroupId: "grp_1", note: "Branch stock",
      createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000,
      resolvedByUid: "", resolvedByName: "", resolvedAtMs: 0,
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("documentTypes").doc("dt_1").set({
      schoolId: SCHOOL_1, name: "Birth Certificate", required: true,
      applicableTo: "ALL", applicableClasses: [], hasExpiry: false, sortOrder: 1, active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentDocuments").doc("stu_1").set({
      schoolId: SCHOOL_1, studentId: "stu_1",
      entries: {
        dt_1: { status: "RECEIVED", receivedDateIso: todayIso, originalHeld: true, noteShort: "Verified", updatedAtMs: 1000, updatedByUid: UID_OWNER },
      },
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("feePolicy").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, schemaVersion: 1, policyRevision: 1,
      effectiveFromDateIso: "2026-04-01", roundingMode: "NEAREST",
      lateFinePolicy: { enabled: true }, installmentPolicy: { enabled: false },
      siblingDiscountPolicy: { enabled: false }, concessionPolicy: { enabled: true },
      oneTimeAdmissionPolicy: { enabled: false },
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockTransfers").doc("sxfer_valid").set({
      fromSchoolId: SCHOOL_1, toSchoolId: SCHOOL_2, itemId: "sitm_1", itemName: "Blazer",
      variantKey: "", quantity: 2, unitCostPaise: 80000, transferGroupId: "grp_valid", note: "Valid",
      status: "PENDING", createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 1000,
      resolvedByUid: "", resolvedByName: "", resolvedAtMs: 0, createdAt: ts, updatedAt: ts,
    });

    // TASK M6: Privacy & DPDP Readiness (5 collections)
    await orgRef.collection("privacyProfile").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, dataControllerName: "Diff School",
      grievanceOfficerName: "Officer", grievanceOfficerPhone: "9000000000",
      grievanceOfficerEmail: "privacy@diff.test", grievanceOfficerAddress: "Main",
      grievanceOfficeHours: "9-3", responseTimePromiseDays: 15,
      dpoName: "", dpoEmail: "", dpoPhone: "", noticeVersion: "1.0",
      noticeEffectiveDateIso: todayIso, languages: ["en", "hi"],
      noticeIntroText: "Intro", noticeRightsText: "Rights", noticeSharingText: "Sharing",
      noticeSecurityText: "Security", incidentGuidanceText: "Guidance",
      categoryPurposeOverrides: {}, requireConsentBeforeAdmissionComplete: false,
      consentPurposes: [], updatedByUid: UID_OWNER, updatedByName: "Owner",
      updatedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("retentionSettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, rules: {}, updatedByUid: UID_OWNER, updatedByName: "Owner",
      updatedAtMs: 1000, updatedAt: ts,
    });
    await orgRef.collection("consentRecords").doc("stu_1").set({
      schoolId: SCHOOL_1, studentId: "stu_1", entries: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("dataRequests").doc("dreq_1").set({
      schoolId: SCHOOL_1, type: "ACCESS_COPY", studentId: "stu_1", studentDisplayName: "Aarav",
      requestedByName: "Father", requestedByRelation: "Father", receivedDateIso: todayIso,
      channel: "PAPER_FORM", details: "Copy", dueDateIso: "", status: "OPEN", resolutionNote: "",
      handledByUid: UID_OWNER, handledByName: "Owner", closedDateIso: "",
      updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("incidentLog").doc("inc_1").set({
      schoolId: SCHOOL_1, discoveredDateIso: todayIso, whatHappened: "Misplaced list",
      affectedCategories: ["STUDENT_BASIC"], approxStudentCount: 5, containmentSteps: "Recovered",
      reportedToAuthority: false, authorityReportedDateIso: "", reportedToParents: false,
      parentsReportedDateIso: "", status: "CONTAINED",
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });

    // Extended fixtures for RULES-SLIM-3 differential probes (M4 Curriculum, M5 Library, M8/C1/M6/Stock/Docs edges)
    const sampleCh = [{ id: "ch_1", order: 1, title: "Chapter 1", topics: ["T1"], plannedStartDate: "2026-04-01", plannedEndDate: "2026-04-15", plannedPeriods: 6 }];
    await orgRef.collection("curriculumPlans").doc("curr_p1").set({
      schoolId: SCHOOL_1, session: "2026-2027", className: "5", subjectName: "Maths",
      chapters: sampleCh, progressByChapterId: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("curriculumPlans").doc("curr_p_other").set({
      schoolId: SCHOOL_1, session: "2026-2027", className: "7", subjectName: "Geography",
      chapters: sampleCh, progressByChapterId: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("curriculumPlans").doc("curr_p_del").set({
      schoolId: SCHOOL_1, session: "2026-2027", className: "8", subjectName: "Civics",
      chapters: sampleCh, progressByChapterId: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("curriculumTemplates").doc("tpl_1").set({
      schoolId: SCHOOL_1, name: "Std 5 Maths", subjectName: "Maths", description: "Base", chapters: sampleCh,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("curriculumTemplates").doc("tpl_del").set({
      schoolId: SCHOOL_1, name: "Del Tpl", subjectName: "Maths", description: "Del", chapters: sampleCh,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("curriculumSettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, slightlyBehindPct: 10, behindPct: 25,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });

    const libCopies = [
      { accessionNumber: "LIB-0001", status: "AVAILABLE", activeLoanId: "", shelfLocation: "A1", conditionNote: "" },
      { accessionNumber: "LIB-0002", status: "ISSUED", activeLoanId: "libl_1", shelfLocation: "A1", conditionNote: "" },
    ];
    const libMeta = { publisher: "NCERT", edition: "2026", isbn: "1234", language: "Hindi", category: "Story", shelfLocation: "A1", notes: "" };
    await orgRef.collection("libraryBooks").doc("libb_1").set({
      schoolId: SCHOOL_1, title: "Panchatantra", author: "Vishnu", pricePaise: 25000, copies: libCopies,
      activeLoanByAccession: { "LIB-0002": "libl_1" }, archived: false, hasHistory: false, totalIssuesCount: 0,
      meta: libMeta, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("libraryBooks").doc("libb_hist").set({
      schoolId: SCHOOL_1, title: "Ramayana", author: "Valmiki", pricePaise: 30000, copies: libCopies,
      activeLoanByAccession: {}, archived: false, hasHistory: true, totalIssuesCount: 3,
      meta: libMeta, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("libraryBooks").doc("libb_arch").set({
      schoolId: SCHOOL_1, title: "Archived Book", author: "Author", pricePaise: 10000, copies: libCopies,
      activeLoanByAccession: {}, archived: true, hasHistory: true, totalIssuesCount: 1,
      meta: libMeta, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("libraryBooks").doc("libb_del").set({
      schoolId: SCHOOL_1, title: "Deletable Book", author: "Author", pricePaise: 10000, copies: libCopies,
      activeLoanByAccession: {}, archived: false, hasHistory: false, totalIssuesCount: 0,
      meta: libMeta, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    const loanMeta = {
      borrowerClass: "5", borrowerSection: "A", borrowerRollOrCode: "1", borrowerPhone: "9000000000",
      returnDateIso: "", returnCondition: "", fineReceiptNo: "", fineNote: "",
      issuedByUid: UID_OWNER, issuedByName: "Owner", returnedByUid: "", returnedByName: "",
    };
    const mkLoan = (ov = {}) => ({
      schoolId: SCHOOL_1, bookId: "libb_1", bookTitle: "Panchatantra", accessionNumber: "LIB-0002",
      borrowerType: "STUDENT", borrowerId: "stu_1", borrowerName: "Aarav",
      issueDateIso: "2026-05-01", dueDateIso: "2026-05-08", renewCount: 0, status: "ISSUED",
      fineDuePaise: 0, finePaidPaise: 0, fineStatus: "NONE", fineReceiptId: "",
      meta: loanMeta, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
      ...ov,
    });
    await orgRef.collection("libraryLoans").doc("libl_1").set(mkLoan());
    await orgRef.collection("libraryLoans").doc("libl_fee").set(mkLoan({
      accessionNumber: "LIB-0001", status: "RETURNED", fineDuePaise: 5000, finePaidPaise: 0, fineStatus: "PENDING",
    }));
    await orgRef.collection("libraryLoans").doc("libl_del_ok").set(mkLoan({
      accessionNumber: "LIB-0003", status: "RETURNED", fineDuePaise: 0, finePaidPaise: 0, fineStatus: "NONE", fineReceiptId: "",
    }));
    await orgRef.collection("libraryLoans").doc("libl_del_fine").set(mkLoan({
      accessionNumber: "LIB-0004", status: "RETURNED", fineDuePaise: 2000, finePaidPaise: 2000, fineStatus: "PAID", fineReceiptId: "rcpt_1",
    }));
    await orgRef.collection("librarySettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, studentLoanDays: 7, staffLoanDays: 14, studentMaxBooks: 2, staffMaxBooks: 5,
      maxRenewals: 1, allowRenewWhenOverdue: false, finesEnabled: true, lateFinePerDayPaise: 500,
      fineGraceDays: 1, fineCapPerBookPaise: 10000,
      cfg: { damagedChargeMode: "FIXED_PAISE", damagedChargeValue: 0, lostChargeMode: "PERCENT_OF_PRICE", lostChargeValue: 100, accessionPrefix: "LIB", nextAccessionNumber: 5 },
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, updatedAt: ts,
    });

    await orgRef.collection("childSummaries").doc("ch_ext").set({
      ...childBase, childKey: "ch_ext", status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [UID_GUARDIAN],
    });
    await orgRef.collection("parentLinkCodes").doc("EXTC2345").set({
      code: "EXTC2345", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_ext",
      expiresAtMs: Date.now() + 86400000, usesLeft: 2, maxUses: 4, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("parentLinkCodes").doc("EXP23456").set({
      code: "EXP23456", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_ext",
      expiresAtMs: Date.now() - 1000, usesLeft: 2, maxUses: 4, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("parentLinkCodes").doc("REV23456").set({
      code: "REV23456", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_ext",
      expiresAtMs: Date.now() + 86400000, usesLeft: 2, maxUses: 4, revoked: true, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("dataRequests").doc("dreq_ext").set({
      schoolId: SCHOOL_1, type: "ACCESS_COPY", studentId: "stu_1", studentDisplayName: "Aarav",
      requestedByName: "Father", requestedByRelation: "Father", receivedDateIso: todayIso,
      channel: "PAPER_FORM", details: "Copy", dueDateIso: "", status: "OPEN", resolutionNote: "",
      handledByUid: UID_OWNER, handledByName: "Owner", closedDateIso: "",
      updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("incidentLog").doc("inc_ext").set({
      schoolId: SCHOOL_1, discoveredDateIso: todayIso, whatHappened: "Misplaced list",
      affectedCategories: ["STUDENT_BASIC"], approxStudentCount: 5, containmentSteps: "Recovered",
      reportedToAuthority: false, authorityReportedDateIso: "", reportedToParents: false,
      parentsReportedDateIso: "", status: "CONTAINED",
      updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("documentTypes").doc("dt_del").set({
      schoolId: SCHOOL_1, name: "Temp Doc", required: false,
      applicableTo: "ALL", applicableClasses: [], hasExpiry: false, sortOrder: 9, active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockCategories").doc("scat_del").set({
      schoolId: SCHOOL_1, name: "Del Cat", sortOrder: 9, active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockItems").doc("sitm_del").set({
      schoolId: SCHOOL_1, categoryId: "scat_1", name: "Del Item", unit: "pcs",
      sellingPricePaise: 100, defaultCostPaise: 50, lowStockThreshold: 1,
      trackBySize: false, variants: [], feeLinkEnabled: false, feeHeadId: "",
      legacyCatalogueItemId: "", active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockSuppliers").doc("ssup_del").set({
      schoolId: SCHOOL_1, name: "Del Supplier", phone: "9000011111", notes: "", active: true,
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });

    // TASK M10: Driver link codes + bus summaries
    const busBase = {
      schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
      busName: "North Bus 1", busNumber: "UP32 AB 1234",
      updatedAtMs: Date.now() - 5000, publishedAtMs: Date.now() - 5000,
      summaryHash: "0123456789abcdef0123456789abcdef", truncated: false,
      routes: [
        {
          routeName: "North", shift: "MORNING",
          stops: [{ order: 1, stopName: "Gate", plannedTime: "07:30", students: [{ childKey: "stu_1", childName: "Aarav", className: "5", section: "A", rollNo: 1, guardianCount: 1 }] }],
        },
      ],
    };
    await orgRef.collection("busSummaries").doc("bus_ext").set({
      ...busBase, busKey: "bus_ext", driverUids: [UID_DRIVER_1], status: "ACTIVE",
    });
    await orgRef.collection("busSummaries").doc("bus_inactive").set({
      ...busBase, busKey: "bus_inactive", driverUids: [UID_DRIVER_1], status: "INACTIVE",
    });
    await orgRef.collection("busSummaries").doc("bus_full_cap").set({
      ...busBase, busKey: "bus_full_cap", driverUids: [UID_DRIVER_1, UID_DRIVER_2], status: "ACTIVE",
    });
    await orgRef.collection("driverLinkCodes").doc("DRVC2345").set({
      code: "DRVC2345", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
      expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("driverLinkCodes").doc("DRVCFULL").set({
      code: "DRVCFULL", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_full_cap",
      expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("driverLinkCodes").doc("DRVCEXP1").set({
      code: "DRVCEXP1", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
      expiresAtMs: Date.now() - 1000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("driverLinkCodes").doc("DRVCREV1").set({
      code: "DRVCREV1", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
      expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: true, createdBy: UID_OWNER, createdAtMs: 1000,
    });
    await orgRef.collection("driverLinkCodes").doc("DRVCINAC").set({
      code: "DRVCINAC", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_inactive",
      expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_OWNER, createdAtMs: 1000,
    });

    await db.doc("appConfig/adsConfig").set({ globalEnabled: true });
    await db.doc("subscriptionPurchaseLocks/lock_1").set({ a: 1 });
    await db.doc("rewardedAdNonces/nonce_1").set({ a: 1 });
    await db.doc("rewardedAdTransactions/tx_1").set({ a: 1 });
  });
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

test("Differential matrix across all collections and roles", async () => {
  await seedWorld();
  const c = makeContexts();
  const ts = pastTs(3000);
  const todayIso = new Date().toISOString().slice(0, 10);
  const todayEpoch = Math.floor(Date.now() / 86400000);
  const orgP = `organisations/${ORG_ID}`;
  const s1P = `${orgP}/schools/${SCHOOL_1}`;

  // 1. Default deny & server-only collections & appConfig
  for (const r of ["OWNER", "OUTSIDER", "ANON"]) {
    await probe(`unknown_coll.get.${r}`, () => c[r].doc("unknownColl/x").get());
    await probe(`subLocks.get.${r}`, () => c[r].doc("subscriptionPurchaseLocks/lock_1").get());
    await probe(`rewardNonces.get.${r}`, () => c[r].doc("rewardedAdNonces/nonce_1").get());
    await probe(`rewardTx.get.${r}`, () => c[r].doc("rewardedAdTransactions/tx_1").get());
    await probe(`appConfig_other.get.${r}`, () => c[r].doc("appConfig/other").get());
  }
  for (const r of ["OWNER", "APP_OWNER", "ANON"]) {
    await probe(`appConfig_ads.get.${r}`, () => c[r].doc("appConfig/adsConfig").get());
    await probe(`appConfig_ads.update.${r}`, () => c[r].doc("appConfig/adsConfig").update({ todayBannerEnabled: true, updatedAt: ts }));
  }
  await probe(`appConfig_ads.list.APP_OWNER`, () => c.APP_OWNER.collection("appConfig").get());
  await probe(`appConfig_ads.update_invalid.APP_OWNER`, () => c.APP_OWNER.doc("appConfig/adsConfig").update({ planTrialDays: 999 }));

  // 2. users/{uid}
  await probe("users.get.self", () => c.S1_EDIT.doc(`users/${UID_S1_EDIT}`).get());
  await probe("users.get.other", () => c.OWNER.doc(`users/${UID_S1_EDIT}`).get());
  await probe("users.list.OWNER", () => c.OWNER.collection("users").get());
  await probe("users.create.self", () => c.OUTSIDER.doc(`users/${UID_OUTSIDER}`).set({ uid: UID_OUTSIDER, name: "Out", email: "o@t.co", memberships: [], pendingRequests: [], createdAt: ts, updatedAt: ts }));
  await probe("users.create.mismatch_uid", () => c.OUTSIDER.doc("users/someone_else").set({ uid: "someone_else", name: "X", email: "x@t.co", memberships: [], pendingRequests: [], createdAt: ts, updatedAt: ts }));
  await probe("users.update.self", () => c.S1_EDIT.doc(`users/${UID_S1_EDIT}`).update({ name: "S1E2", updatedAt: ts }));
  await probe("users.update.bad_createdAt", () => c.S1_EDIT.doc(`users/${UID_S1_EDIT}`).update({ createdAt: ts, updatedAt: ts }));
  await probe("users.delete.self", () => c.OUTSIDER.doc(`users/${UID_OUTSIDER}`).delete());
  await probe("users.delete.other", () => c.OWNER.doc(`users/${UID_S1_EDIT}`).delete());

  // 3. orgCodes/{code} & organisations/{orgId}
  for (const r of ["OWNER", "OUTSIDER", "ANON"]) {
    await probe(`orgCodes.get.${r}`, () => c[r].doc(`orgCodes/${ORG_CODE}`).get());
  }
  await probe("orgCodes.list.OWNER", () => c.OWNER.collection("orgCodes").get());
  await probe("orgCodes.get_invalid_id.OWNER", () => c.OWNER.doc("orgCodes/AB").get());
  await probe("orgCodes.update.OWNER", () => c.OWNER.doc(`orgCodes/${ORG_CODE}`).update({ name: "DiffRenamed" }));
  await probe("orgCodes.update.OUTSIDER", () => c.OUTSIDER.doc(`orgCodes/${ORG_CODE}`).update({ name: "Hijack" }));

  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "NONE", "REMOVED", "OUTSIDER", "ANON"]) {
    await probe(`org.get.${r}`, () => c[r].doc(orgP).get());
  }
  await probe("org.list.OWNER", () => c.OWNER.collection("organisations").get());
  await probe("org.update.OWNER", () => c.OWNER.doc(orgP).update({ name: "Diff School 2", updatedAt: ts }));
  await probe("org.update.S1_EDIT", () => c.S1_EDIT.doc(orgP).update({ name: "Diff School 3", updatedAt: ts }));
  await probe("org.update.S1_VIEW", () => c.S1_VIEW.doc(orgP).update({ name: "No", updatedAt: ts }));
  await probe("org.update_sub_forbidden.OWNER", () => c.OWNER.doc(orgP).update({ subscription: { status: "active" }, updatedAt: ts }));
  await probe("org.delete.ADMIN", () => c.ADMIN.doc(orgP).delete());

  // Atomic org create batch + teardown delete tested on org_new_diff
  const newOrgId = "org_diff_new";
  const newCode = "diff-new-01";
  {
    const batch = c.OUTSIDER.batch();
    batch.set(c.OUTSIDER.doc(`orgCodes/${newCode}`), { orgId: newOrgId, name: "New Sch", ownerUid: UID_OUTSIDER, createdAt: ts });
    batch.set(c.OUTSIDER.doc(`organisations/${newOrgId}`), {
      name: "New Sch", code: newCode, ownerUid: UID_OUTSIDER, contactMobile: "", contactEmail: "",
      settings: { currentSession: "2026-2027", sessionsCsv: "2026-2027", passPercent: 33, showPhotoAndAdmOnAnnual: false, showClassRank: true, lastBackupEpochMs: 0 },
      createdAt: ts, updatedAt: ts,
    });
    batch.set(c.OUTSIDER.doc(`organisations/${newOrgId}/members/${UID_OUTSIDER}`), memberDoc(UID_OUTSIDER, "OWNER", perms("edit"), { allSchools: true }));
    await probe("org_create_batch.OUTSIDER", () => batch.commit());
  }

  // 4. members, joinRequests, inviteCodes, savedRoles, auditLog, deletedUsers
  for (const r of ["OWNER", "S1_EDIT", "S1_VIEW", "NONE", "REMOVED", "OUTSIDER"]) {
    await probe(`members.get_other.${r}`, () => c[r].doc(`${orgP}/members/${UID_OWNER}`).get());
    await probe(`members.list.${r}`, () => c[r].collection(`${orgP}/members`).get());
  }
  await probe("members.get_self.NONE", () => c.NONE.doc(`${orgP}/members/${UID_NONE}`).get());
  await probe("members.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/members/m_new1`).set(memberDoc("m_new1", "TEACHER", perms("none", { salary: "none" }))));
  await probe("members.create_salary_esc.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/members/m_new2`).set(memberDoc("m_new2", "TEACHER", perms("none", { salary: "edit" }))));
  await probe("members.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/members/mem_upd_1`).update({ status: "removed", updatedAt: ts }));
  await probe("members.update_self_adfree.NONE", () => c.NONE.doc(`${orgP}/members/${UID_NONE}`).update({
    adFreeUntil: Timestamp.fromMillis(Date.now() + 3600000),
    adsWatchedWindow: { windowStartAt: ts, countInWindow: 1, dailyDateKey: todayIso, dailyCount: 1, totalCount: 1, lastRewardedAt: firebaseCompat.firestore.FieldValue.serverTimestamp() },
    updatedAt: ts,
  }));
  await probe("members.delete_other.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/members/mem_del_1`).delete());
  await probe("members.delete_other.OWNER", () => c.OWNER.doc(`${orgP}/members/mem_del_1`).delete());

  // invite redeem batch (use dedicated UID_INVITE_JOINER so OUTSIDER stays non-member)
  {
    const batch = c.INV_JOINER.batch();
    batch.set(c.INV_JOINER.doc(`${orgP}/members/${UID_INVITE_JOINER}`), {
      ...memberDoc(UID_INVITE_JOINER, "TEACHER", perms("none")), inviteCodeUsed: "INV001",
    });
    batch.update(c.INV_JOINER.doc(`${orgP}/inviteCodes/INV001`), { usedByUid: UID_INVITE_JOINER, usedAt: ts });
    await probe("invite_redeem_batch.INV_JOINER", () => batch.commit());
  }

  for (const r of ["S1_EDIT", "S1_VIEW", "NONE", "OUTSIDER"]) {
    await probe(`joinReq.get.${r}`, () => c[r].doc(`${orgP}/joinRequests/req_1`).get());
  }
  await probe("joinReq.create.OUTSIDER", () => c.OUTSIDER.doc(`${orgP}/joinRequests/${UID_OUTSIDER}`).set({
    uid: UID_OUTSIDER, name: "Out", email: "o@t.co", message: "Hi", requestedRole: "TEACHER", status: "pending", createdAt: ts, updatedAt: ts,
  }));
  await probe("joinReq.update_approve.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/joinRequests/req_1`).update({ status: "approved", reviewedByUid: UID_S1_EDIT, updatedAt: ts }));
  await probe("joinReq.update_approve.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/joinRequests/req_1`).update({ status: "rejected", updatedAt: ts }));

  await probe("inviteCodes.get.OUTSIDER", () => c.OUTSIDER.doc(`${orgP}/inviteCodes/INV001`).get());
  await probe("inviteCodes.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/inviteCodes`).get());
  await probe("inviteCodes.list.NONE", () => c.NONE.collection(`${orgP}/inviteCodes`).get());
  await probe("inviteCodes.create.ADMIN", () => c.ADMIN.doc(`${orgP}/inviteCodes/INV002`).set({
    code: "INV002", orgId: ORG_ID, orgName: "Diff", presetRole: "TEACHER", allSchools: false, schools: [SCHOOL_1],
    permissions: perms("none"), createdByUid: UID_ADMIN, expiresAt: futureTs(), usedByUid: "", createdAt: ts,
  }));
  await probe("inviteCodes.create.OWNER", () => c.OWNER.doc(`${orgP}/inviteCodes/INV003`).set({
    code: "INV003", orgId: ORG_ID, orgName: "Diff", presetRole: "TEACHER", allSchools: false, schools: [SCHOOL_1],
    permissions: perms("none"), createdByUid: UID_OWNER, expiresAt: futureTs(), usedByUid: "", createdAt: ts,
  }));

  await probe("savedRoles.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/savedRoles`).get());
  await probe("savedRoles.create.OWNER", () => c.OWNER.doc(`${orgP}/savedRoles/role_2`).set({ name: "Cashier", permissions: perms("view"), createdByUid: UID_OWNER, updatedByUid: UID_OWNER, createdAt: ts, updatedAt: ts }));
  await probe("savedRoles.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/savedRoles/role_3`).set({ name: "Cashier", permissions: perms("view"), createdByUid: UID_S1_EDIT, updatedByUid: UID_S1_EDIT, createdAt: ts, updatedAt: ts }));

  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "NONE"]) {
    await probe(`auditLog.list.${r}`, () => c[r].collection(`${orgP}/auditLog`).get());
  }
  await probe("auditLog.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/auditLog/aud_2`).set({ actorUid: UID_S1_EDIT, actorName: "S1E", action: "TEST", targetType: "student", targetId: "s1", summary: "ok", createdAt: ts }));
  await probe("auditLog.delete.OWNER", () => c.OWNER.doc(`${orgP}/auditLog/aud_1`).delete());

  await probe("deletedUsers.list.NONE", () => c.NONE.collection(`${orgP}/deletedUsers`).get());
  await probe("deletedUsers.create_self.NONE", () => c.NONE.doc(`${orgP}/deletedUsers/${UID_NONE}`).set({ uid: UID_NONE, deletedAt: ts }));
  await probe("deletedUsers.create_other.OWNER", () => c.OWNER.doc(`${orgP}/deletedUsers/other`).set({ uid: "other", deletedAt: ts }));

  // 5. schools + nested subcollections (students, marks, markEditLogs, coScholastic, termInfo)
  for (const r of ["OWNER", "S1_EDIT", "S2_EDIT", "REMOVED", "OUTSIDER"]) {
    await probe(`schools.get_s1.${r}`, () => c[r].doc(s1P).get());
    await probe(`schools.list.${r}`, () => c[r].collection(`${orgP}/schools`).get());
  }
  await probe("schools.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/schools/sch_diff_3`).set({
    schoolKey: "sch_diff_3", name: "B3", address: "A", mobile: "9", email: "b@s.co", logoBase64: "", active: true, classGroups: [], classes: [], createdAt: ts, updatedAt: ts,
  }));
  await probe("schools.update.S1_VIEW", () => c.S1_VIEW.doc(s1P).update({ name: "Nope", updatedAt: ts }));
  await probe("schools.delete.ADMIN", () => c.ADMIN.doc(s1P).delete());

  for (const r of ["OWNER", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "TCHR_S", "OUTSIDER"]) {
    await probe(`students.list.${r}`, () => c[r].collection(`${s1P}/students`).get());
  }
  const newStu = {
    schoolId: SCHOOL_1, classId: "c5", session: "2026-2027", admNo: "A99", name: "Zoya",
    fatherName: "F", motherName: "M", dob: "2015-02-02", mobile: "9000", address: "Addr",
    photoBase64: "", className: "5", section: "A", rollNo: 9, sample: false, createdAt: ts, updatedAt: ts,
  };
  await probe("students.create.S1_EDIT", () => c.S1_EDIT.doc(`${s1P}/students/stu_cr1`).set(newStu));
  await probe("students.create.S2_EDIT", () => c.S2_EDIT.doc(`${s1P}/students/stu_cr2`).set(newStu));
  await probe("students.create.S1_VIEW", () => c.S1_VIEW.doc(`${s1P}/students/stu_cr3`).set(newStu));
  await probe("students.create_invalid_roll.OWNER", () => c.OWNER.doc(`${s1P}/students/stu_cr4`).set({ ...newStu, rollNo: 0 }));
  await probe("students.update_transport.S1_EDIT", () => c.S1_EDIT.doc(`${s1P}/students/stu_1`).update({ usesTransport: true, updatedAt: ts }));
  await probe("students.delete.S1_VIEW", () => c.S1_VIEW.doc(`${s1P}/students/stu_del`).delete());
  await probe("students.delete.S1_EDIT", () => c.S1_EDIT.doc(`${s1P}/students/stu_del`).delete()); // PM-2

  for (const r of ["OWNER", "S1_EDIT", "S1_VIEW", "S2_EDIT", "TCHR_S", "TCHR_O", "NONE"]) {
    await probe(`marks.get_maths.${r}`, () => c[r].doc(`${s1P}/marks/mrk_1`).get());
    await probe(`marks.get_sci.${r}`, () => c[r].doc(`${s1P}/marks/mrk_sci`).get());
    await probe(`marks.list.${r}`, () => c[r].collection(`${s1P}/marks`).get());
  }
  await probe("marks.create_scoped.TCHR_S", () => c.TCHR_S.doc(`${s1P}/marks/mrk_new1`).set({
    studentId: "stu_1", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T1_UT", rawValue: "19", updatedByUid: UID_TEACHER_SCOPED, createdAt: ts, updatedAt: ts,
  }));
  await probe("marks.create_closed_exam.TCHR_S", () => c.TCHR_S.doc(`${s1P}/marks/mrk_new2`).set({
    studentId: "stu_1", schoolId: SCHOOL_1, className: "5", subjectName: "Maths", componentKey: "T2_EXAM", rawValue: "19", updatedByUid: UID_TEACHER_SCOPED, createdAt: ts, updatedAt: ts,
  }));
  await probe("marks.update.S1_EDIT", () => c.S1_EDIT.doc(`${s1P}/marks/mrk_1`).update({ rawValue: "20", updatedByUid: UID_S1_EDIT, updatedAt: ts }));

  await probe("markEditLogs.list.S1_VIEW", () => c.S1_VIEW.collection(`${s1P}/markEditLogs`).get());
  await probe("markEditLogs.create.TCHR_S", () => c.TCHR_S.doc(`${s1P}/markEditLogs/mlog_2`).set({
    markDocId: "mrk_1", studentId: "stu_1", studentName: "Aarav", schoolId: SCHOOL_1, className: "5", subjectName: "Maths",
    componentKey: "T1_UT", oldValue: "18", newValue: "19", editorUid: UID_TEACHER_SCOPED, editorName: "S", clientEditedAtMs: 1000, createdAt: ts,
  }));
  await probe("markEditLogs.update.OWNER", () => c.OWNER.doc(`${s1P}/markEditLogs/mlog_1`).update({ newValue: "99" }));

  for (const r of ["OWNER", "S1_VIEW", "TCHR_S", "TCHR_O", "S2_EDIT"]) {
    await probe(`coScholastic.list.${r}`, () => c[r].collection(`${s1P}/coScholastic`).get());
    await probe(`termInfo.list.${r}`, () => c[r].collection(`${s1P}/termInfo`).get());
  }
  await probe("coScholastic.create.TCHR_S", () => c.TCHR_S.doc(`${s1P}/coScholastic/co_2`).set({
    studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, areaCode: "SPORTS", grade: "A", updatedByUid: UID_TEACHER_SCOPED, createdAt: ts, updatedAt: ts,
  }));
  await probe("coScholastic.create.TCHR_O", () => c.TCHR_O.doc(`${s1P}/coScholastic/co_3`).set({
    studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, areaCode: "SPORTS", grade: "A", updatedByUid: UID_TEACHER_OTHER, createdAt: ts, updatedAt: ts,
  }));
  await probe("termInfo.update.TCHR_S", () => c.TCHR_S.doc(`${s1P}/termInfo/ti_1`).update({ daysPresent: 82, updatedByUid: UID_TEACHER_SCOPED, updatedAt: ts }));
  await probe("termInfo.update.TCHR_O", () => c.TCHR_O.doc(`${s1P}/termInfo/ti_1`).update({ daysPresent: 82, updatedByUid: UID_TEACHER_OTHER, updatedAt: ts }));

  // 6. All org-level collections (teachers .. parentLinkCodes)
  const stdCols = [
    ["teachers", `${orgP}/teachers/tchr_scoped`, `${orgP}/teachers`, "S1_EDIT", "S1_VIEW", "NONE", { // PM-8 (delete -> DENY for S1_EDIT)
      name: "T New", mobile: "9", email: "t@s.co", photoBase64: "", subjects: ["Eng"], schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: "", createdAt: ts, updatedAt: ts,
    }, { name: "Updated", updatedAt: ts }],
    ["periodStructures", `${orgP}/periodStructures/${SCHOOL_1}`, `${orgP}/periodStructures`, "S1_EDIT", "S1_VIEW", "NONE", null, { workingDays: ["MON", "TUE"], updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["classAssignments", `${orgP}/classAssignments/ca_1`, `${orgP}/classAssignments`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, className: "6", section: "A", classTeacherId: "tchr_scoped", subjectAssignments: [], updatedByUid: UID_S1_EDIT, createdAt: ts, updatedAt: ts,
    }, { classTeacherId: "tchr_other", updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["subjectRules", `${orgP}/subjectRules/sr_1`, `${orgP}/subjectRules`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, subjectName: "Hindi", preferredTimeOfDay: "MORNING", allowDoublePeriod: false, maxOncePerDay: true, updatedByUid: UID_S1_EDIT, createdAt: ts, updatedAt: ts,
    }, { maxOncePerDay: false, updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["timetableCells", `${orgP}/timetableCells/tt_1`, `${orgP}/timetableCells`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", day: "TUE", slotId: "p1", subjectName: "Maths",
      teacherId: "tchr_scoped", teacherName: "S", locked: false, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { subjectName: "Eng", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["timetableLayouts", `${orgP}/timetableLayouts/${SCHOOL_1}`, `${orgP}/timetableLayouts`, "S1_EDIT", "S1_VIEW", "NONE", null, { workingDays: ["MON", "TUE"], updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["teacherLeaves", `${orgP}/teacherLeaves/lv_1`, `${orgP}/teacherLeaves`, "S1_EDIT", "S1_VIEW", "NONE", { // PM-9 (delete -> DENY for S1_EDIT)
      teacherId: "tchr_scoped", teacherName: "S", startDate: todayIso, endDate: todayIso, reasonType: "SICK", reasonNote: "Fever",
      halfDay: false, halfDaySlotIds: [], status: "PENDING", requestedByUid: UID_S1_EDIT, requestedByName: "S1E",
      approvedByUid: "", approvedByName: "", approvedAtMs: 0, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { status: "APPROVED", approvedByUid: UID_S1_EDIT, approvedByName: "S1E", approvedAtMs: 2000, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["substitutions", `${orgP}/substitutions/sub_1`, `${orgP}/substitutions`, "S1_EDIT", "S1_VIEW", "NONE", {
      date: todayIso, day: "MON", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", slotId: "p2", slotLabel: "P2",
      startMinutes: 520, endMinutes: 560, subjectName: "Maths", absentTeacherId: "tchr_scoped", absentTeacherName: "S", leaveId: "",
      substituteTeacherId: "tchr_other", substituteTeacherName: "O", overrideUsed: false, overrideReason: "",
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { substituteTeacherId: "t3", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["timetableUndoSnapshots", `${orgP}/timetableUndoSnapshots/undo_1`, `${orgP}/timetableUndoSnapshots`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", scopeLabel: "All", classNameFilter: "", sectionFilter: "", seedUsed: 1,
      previousCells: [], affectedCellIds: [], createdByUid: UID_S1_EDIT, createdByName: "S1E", createdAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { scopeLabel: "C5", updatedAt: ts }],
    ["teacherScopes", `${orgP}/teacherScopes/${UID_TEACHER_SCOPED}`, `${orgP}/teacherScopes`, "S1_EDIT", "S1_VIEW", "NONE", {
      uid: "mem_new_t", teacherId: "t1", teacherName: "T", assignedClassSectionSubjects: [], classTeacherSections: [], updatedByUid: UID_S1_EDIT, updatedAt: ts,
    }, { teacherName: "Updated", updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["teacherAttendance", `${orgP}/teacherAttendance/ta_1`, `${orgP}/teacherAttendance`, "S1_EDIT", "S1_VIEW", "NONE", {
      date: todayIso, schoolId: SCHOOL_1, teacherId: "tchr_other", teacherName: "O", status: "PRESENT", note: "", linkedLeaveId: "",
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { status: "ABSENT", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["schoolCalendars", `${orgP}/schoolCalendars/cal_1`, `${orgP}/schoolCalendars`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2027-2028", workingDays: ["MON"], holidays: [], halfWorkingDays: [], workingDayExceptions: [],
      term1StartDate: "2027-04-01", term1EndDate: "2027-09-30", term2StartDate: "2027-10-01", term2EndDate: "2028-03-31",
      updatedByUid: UID_S1_EDIT, createdAt: ts, updatedAt: ts,
    }, { workingDays: ["MON", "TUE"], updatedByUid: UID_S1_EDIT, updatedAt: ts }],
    ["feeStructures", `${orgP}/feeStructures/fs_1`, `${orgP}/feeStructures`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2027-2028", monthOrder: ["APR"], chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
      tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [], frozenPastCellAmountsByClass: {},
      maxConcessionPercentWithoutAdminApproval: 20, messageTemplates: {}, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { maxConcessionPercentWithoutAdminApproval: 15, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["studentFeeOverrides", `${orgP}/studentFeeOverrides/fo_1`, `${orgP}/studentFeeOverrides`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", cellOverrides: {}, remark: "Disc2",
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { remark: "Disc3", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["feeMessageSentLogs", `${orgP}/feeMessageSentLogs/fms_1`, `${orgP}/feeMessageSentLogs`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", className: "5", section: "A",
      guardianName: "F", normalizedMobile: "9000", messageType: "FEE_DUE_REMINDER", contextKey: "MAY",
      messageText: "Pay due", channel: "WHATSAPP", sentByUid: UID_S1_EDIT, sentByName: "S1E", sentAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { messageText: "Updated", updatedAt: ts }],
    ["schoolNotices", `${orgP}/schoolNotices/not_1`, `${orgP}/schoolNotices`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, title: "Exam", bodyText: "Soon", noticeDateIso: todayIso,
      createdByUid: UID_S1_EDIT, createdByName: "S1E", createdAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { bodyText: "Monday", updatedAt: ts }],
    ["cashBookSettings", `${orgP}/cashBookSettings/cbset_${SCHOOL_1}`, `${orgP}/cashBookSettings`, "S1_EDIT", "S1_VIEW", "NONE", null, { expenseCategories: ["Stationery", "Misc"], updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["cashBookDayClosings", `${orgP}/cashBookDayClosings/cbd_1`, `${orgP}/cashBookDayClosings`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, dateIso: "2026-12-01", openingCashBalance: 100, cashInTotal: 50, cashOutTotal: 20,
      expectedClosingCash: 130, countedCash: 130, cashDifference: 0, nonCashInTotal: 0, nonCashOutTotal: 0, note: "",
      closedByUid: UID_S1_EDIT, closedByName: "S1E", closedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { note: "OK", updatedAt: ts }],
    ["enquirySettings", `${orgP}/enquirySettings/enqs_1`, `${orgP}/enquirySettings`, "S1_EDIT", "S1_VIEW", "NONE", null, { sources: ["Walk-in", "Call"], updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["admissionEnquiries", `${orgP}/admissionEnquiries/enq_1`, `${orgP}/admissionEnquiries`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", childName: "Kabir", classWanted: "2", guardianName: "Amit", mobile: "900",
      source: "Walk-in", notes: "", enquiryDateIso: todayIso, nextFollowUpDateIso: todayIso, status: "NEW", lostReason: "",
      convertedStudentDocId: "", convertedStudentAdmNo: "", convertedAtMs: 0,
      createdByUid: UID_S1_EDIT, createdByName: "S1E", createdAtMs: 1000,
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { status: "CONTACTED", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, updatedAt: ts }],
    ["examSchedules", `${orgP}/examSchedules/ex_1`, `${orgP}/examSchedules`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", examType: "UT_II", title: "UT 2", entries: [],
      withholdAdmitCardAboveDuesRs: 0, admitCardOverrideStudentIds: [], admitCardInstructions: "",
      createdByUid: UID_S1_EDIT, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, updatedAt: ts,
    }, { title: "UT 1 Rev", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["examInvigilatorDuties", `${orgP}/examInvigilatorDuties/duty_1`, `${orgP}/examInvigilatorDuties`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", examTitle: "UT 1", dateIso: todayIso,
      startTime: "12:00", endTime: "14:00", roomId: "rm_1", roomName: "R1", teacherId: "tchr_scoped",
      teacherUid: UID_TEACHER_SCOPED, teacherName: "S", assignedManually: true, updatedByUid: UID_S1_EDIT, clientEditedAtMs: 1000, updatedAt: ts,
    }, { roomName: "R2", updatedByUid: UID_S1_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["transportRoutes", `${orgP}/transportRoutes/rt_1`, `${orgP}/transportRoutes`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, routeName: "South", vehicleNumber: "UP33", vehicleType: "VAN", seatCapacity: 15,
      driverName: "Shyam", driverPhone: "900", monthlyFeeRs: 800, stops: [], active: true,
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, updatedAt: ts,
    }, { seatCapacity: 42, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["transportSettings", `${orgP}/transportSettings/tset_1`, `${orgP}/transportSettings`, "S1_EDIT", "S1_VIEW", "NONE", null, { expenseCategories: ["Fuel", "Repair"], updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["examRooms", `${orgP}/examRooms/rm_1`, `${orgP}/examRooms`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, roomName: "Room 2", capacity: 35, active: true, updatedByUid: UID_S1_EDIT, clientEditedAtMs: 1000, updatedAt: ts,
    }, { capacity: 32, updatedByUid: UID_S1_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["examSeatings", `${orgP}/examSeatings/seat_1`, `${orgP}/examSeatings`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", examId: "ex_1", allocationMode: "BY_ROLL_NUMBER",
      includedClasses: ["6"], roomIds: ["rm_1"], allocations: [], unallocatedStudentIds: [],
      updatedByUid: UID_S1_EDIT, clientEditedAtMs: 1000, updatedAt: ts,
    }, { allocationMode: "MIXED_BY_CLASS", updatedByUid: UID_S1_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["transportVehicleDocuments", `${orgP}/transportVehicleDocuments/tvd_1`, `${orgP}/transportVehicleDocuments`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, routeId: "rt_1", vehicleNumber: "UP32", docType: "PUC", documentNumber: "P1",
      expiryDateIso: todayIso, photoBase64: "", note: "", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, updatedAt: ts,
    }, { note: "Renewed", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["feeAuditLogs", `${orgP}/feeAuditLogs/fal_1`, `${orgP}/feeAuditLogs`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", action: "ISSUE", targetId: "rcpt_2", studentId: "stu_1", studentName: "Aarav",
      summary: "Issued", actorUid: UID_S1_EDIT, actorName: "S1E", clientCreatedAtMs: 1000, createdAt: ts,
    }, { summary: "Tamper" }],
    ["stockTransactions", `${orgP}/stockTransactions/stk_1`, `${orgP}/stockTransactions`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", itemId: "itm_2", itemName: "Belt", txType: "STOCK_IN", dateIso: todayIso,
      quantityDelta: 5, unitCostRs: 40, totalCostRs: 200, supplier: "XYZ", reason: "",
      createdByUid: UID_S1_EDIT, createdByName: "S1E", createdAtMs: 1000, createdAt: ts,
    }, { quantityDelta: 99 }],
    ["salaryRuleConfigs", `${orgP}/salaryRuleConfigs/salcfg_1`, `${orgP}/salaryRuleConfigs`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", {
      schoolId: SCHOOL_1, perDayBasis: "FIXED_30_DAYS", freeLeavesPerMonth: 1, halfDayAbsenceWeight: 0.5,
      halfDayConsumesFreeLeave: true, lateDaysPerHalfDayPenalty: 3, fixedPerAbsentDayDeductionRs: 0,
      defaultAllowances: [], defaultDeductions: [], allowTeachersToViewOwnSlips: false,
      updatedByUid: UID_SALARY_EDIT, updatedByName: "SE", clientEditedAtMs: 1000, updatedAt: ts,
    }, { freeLeavesPerMonth: 2, updatedByUid: UID_SALARY_EDIT, updatedByName: "SE", clientEditedAtMs: 2000, updatedAt: ts }],
    ["staffSalaryProfiles", `${orgP}/staffSalaryProfiles/salprof_1`, `${orgP}/staffSalaryProfiles`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", {
      staffId: "tchr_other", staffName: "Other", designation: "Teacher", isTeachingStaff: true,
      linkedMemberUid: UID_TEACHER_OTHER, joiningDateIso: "2024-04-01", allSchools: false, schoolIds: [SCHOOL_1], primarySchoolId: SCHOOL_1,
      basicMonthlySalaryRs: 18000, allowances: [], fixedDeductions: [], active: true,
      updatedByUid: UID_SALARY_EDIT, updatedByName: "SE", clientEditedAtMs: 1000, updatedAt: ts,
    }, { basicMonthlySalaryRs: 22000, updatedByUid: UID_SALARY_EDIT, updatedByName: "SE", clientEditedAtMs: 2000, updatedAt: ts }],
    ["salaryMonthlyRecords", `${orgP}/salaryMonthlyRecords/salrec_1`, `${orgP}/salaryMonthlyRecords`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", null, { status: "PAID", updatedByUid: UID_SALARY_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["staffSalaryAdvances", `${orgP}/staffSalaryAdvances/saladv_1`, `${orgP}/staffSalaryAdvances`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", null, { note: "Adj", updatedByUid: UID_SALARY_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["salaryMonthLocks", `${orgP}/salaryMonthLocks/sallock_${SCHOOL_1}_2026-11`, `${orgP}/salaryMonthLocks`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", null, { locked: false, lockedByUid: UID_SALARY_EDIT, updatedByUid: UID_SALARY_EDIT, clientEditedAtMs: 2000, updatedAt: ts }],
    ["salaryAuditLogs", `${orgP}/salaryAuditLogs/salaud_1`, `${orgP}/salaryAuditLogs`, "SAL_EDIT", "SAL_VIEW", "S1_EDIT", {
      schoolId: SCHOOL_1, yearMonth: "2026-12", staffId: "tchr_scoped", staffName: "S", action: "PAY",
      reason: "", summary: "Paid", amountRs: 20000, actorUid: UID_SALARY_EDIT, actorName: "SE", clientCreatedAtMs: 1000, createdAt: ts,
    }, { amountRs: 1 }],
    ["schoolClassOrders", `${orgP}/schoolClassOrders/${SCHOOL_1}`, `${orgP}/schoolClassOrders`, "S1_EDIT", "S1_VIEW", "NONE", null, { orderedClassNames: ["5", "6"], updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts }],
    ["sessionTransitions", `${orgP}/sessionTransitions/tr_1`, `${orgP}/sessionTransitions`, "S1_EDIT", "S1_VIEW", "NONE", null, { completedBatches: 1, updatedAt: ts }],
    ["promotionRecords", `${orgP}/promotionRecords/pr_1`, `${orgP}/promotionRecords`, "S1_EDIT", "S1_VIEW", "NONE", null, { confirmedByUid: UID_S1_EDIT, confirmedByName: "S1E", confirmedAtMs: 2000, updatedAt: ts }],
    ["bulkImportLogs", `${orgP}/bulkImportLogs/bi_1`, `${orgP}/bulkImportLogs`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, session: "2026-2027", fileName: "f.csv", totalRows: 1, addedCount: 1, updatedCount: 0, skippedCount: 0, errorCount: 0,
      updateMatchingEnabled: false, actorUid: UID_OWNER, actorName: "Owner", importedAtMs: 1000, createdAt: ts,
    }, { totalRows: 2 }],
    ["backupExportLogs", `${orgP}/backupExportLogs/be_1`, `${orgP}/backupExportLogs`, "S1_EDIT", "S1_VIEW", "NONE", {
      scope: "SCHOOL", schoolId: SCHOOL_1, fileName: "b.zip", includedSalaryCsv: false, studentCount: 1, receiptCount: 1,
      actorUid: UID_OWNER, actorName: "Owner", actorRole: "OWNER", exportedAtMs: 1000, createdAt: ts,
    }, { studentCount: 2 }],
    ["schoolBirthdayConfigs", `${orgP}/schoolBirthdayConfigs/${SCHOOL_1}`, `${orgP}/schoolBirthdayConfigs`, "S1_EDIT", "S1_VIEW", "NONE", null, { birthdayWishesEnabled: false, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts }],
    ["birthdayWishes", `${orgP}/birthdayWishes/bw_1`, `${orgP}/birthdayWishes`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, personType: "STUDENT", personId: "stu_1", personName: "Aarav", celebrationDateIso: todayIso, celebrationYear: 2026,
      wishedByUid: UID_S1_VIEW, wishedByName: "S1V", wishedAtMs: 1000, channel: "COPY", updatedAt: ts,
    }, { channel: "CARD", updatedAt: ts }],
    ["studentAuthorizedPickups", `${orgP}/studentAuthorizedPickups/pk_1`, `${orgP}/studentAuthorizedPickups`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, studentId: "stu_1", studentAdmNo: "A1", studentName: "Aarav", className: "5", section: "A",
      personName: "Mother", relation: "Mother", mobile: "901", photoBase64: "",
      updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { mobile: "902", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts }],
    ["visitorEntries", `${orgP}/visitorEntries/vis_1`, `${orgP}/visitorEntries`, "S1_EDIT", "S1_VIEW", "NONE", {
      schoolId: SCHOOL_1, dateIso: todayIso, visitorName: "Suresh", mobile: "900", purpose: "Meet", whomToMeet: "Admin",
      timeIn: "11:00", timeOut: "", status: "IN", photoBase64: "",
      recordedByUid: UID_S1_EDIT, recordedByName: "S1E", signedOutByUid: "", signedOutByName: "",
      createdAtMs: 1000, updatedAtMs: 1000, createdAt: ts, updatedAt: ts,
    }, { status: "OUT", timeOut: "11:30", signedOutByUid: UID_S1_EDIT, signedOutByName: "S1E", updatedAtMs: 2000, updatedAt: ts }],
  ];

  for (const [col, docPath, listPath, editActor, viewActor, denyActor, createPayload, updatePayload] of stdCols) {
    for (const r of ["OWNER", editActor, viewActor, "S2_EDIT", denyActor, "OUTSIDER"]) {
      await probe(`${col}.get.${r}`, () => c[r].doc(docPath).get());
      await probe(`${col}.list.${r}`, () => c[r].collection(listPath).get());
    }
    if (createPayload) {
      await probe(`${col}.create.OWNER`, () => c.OWNER.doc(`${listPath}/new_owner_${col}`).set({ ...createPayload, ...(createPayload.createdByUid ? { createdByUid: UID_OWNER } : {}), ...(createPayload.actorUid ? { actorUid: UID_OWNER } : {}), ...(createPayload.updatedByUid ? { updatedByUid: UID_OWNER } : {}), ...(createPayload.sentByUid ? { sentByUid: UID_OWNER } : {}), ...(createPayload.wishedByUid ? { wishedByUid: UID_OWNER } : {}), ...(createPayload.recordedByUid ? { recordedByUid: UID_OWNER } : {}) }));
      await probe(`${col}.create.${editActor}`, () => c[editActor].doc(`${listPath}/new_edit_${col}`).set(createPayload));
      await probe(`${col}.create.${viewActor}`, () => c[viewActor].doc(`${listPath}/new_view_${col}`).set(createPayload));
      await probe(`${col}.create.${denyActor}`, () => c[denyActor].doc(`${listPath}/new_deny_${col}`).set(createPayload));
    }
    await probe(`${col}.update.OWNER`, () => c.OWNER.doc(docPath).update({ ...updatePayload, ...(updatePayload.updatedByUid ? { updatedByUid: UID_OWNER } : {}), ...(updatePayload.signedOutByUid ? { signedOutByUid: UID_OWNER } : {}) }));
    await probe(`${col}.update.${editActor}`, () => c[editActor].doc(docPath).update(updatePayload));
    await probe(`${col}.update.${viewActor}`, () => c[viewActor].doc(docPath).update(updatePayload));
    await probe(`${col}.delete.${viewActor}`, () => c[viewActor].doc(docPath).delete());
    await probe(`${col}.delete.${editActor}`, () => c[editActor].doc(docPath).delete());
    await probe(`${col}.delete.OWNER`, () => c.OWNER.doc(docPath).delete());
  }

  // 7. Special conditional & owner-only collections
  // studentAttendance + editLogs
  for (const r of ["OWNER", "S1_VIEW", "TCHR_S", "TCHR_O", "S2_EDIT", "NONE"]) {
    await probe(`studentAttendance.get.${r}`, () => c[r].doc(`${orgP}/studentAttendance/sa_1`).get());
  }
  await probe("studentAttendance.list.TCHR_S_filtered", () => c.TCHR_S.collection(`${orgP}/studentAttendance`).where("schoolId", "==", SCHOOL_1).where("className", "==", "5").where("section", "==", "A").get());
  await probe("studentAttendance.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/studentAttendance`).get());
  await probe("studentAttendance.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentAttendance/sa_new`).set({
    schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: "2026-12-01", dateEpochDay: todayEpoch,
    entries: { stu_1: "P" }, presentCount: 1, absentCount: 0, leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1,
    updatedByUid: UID_TEACHER_SCOPED, updatedByName: "S", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentAttendance.create.TCHR_O", () => c.TCHR_O.doc(`${orgP}/studentAttendance/sa_new2`).set({
    schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: "2026-12-01", dateEpochDay: todayEpoch,
    entries: { stu_1: "P" }, presentCount: 1, absentCount: 0, leaveCount: 0, lateCount: 0, halfDayCount: 0, totalStudents: 1,
    updatedByUid: UID_TEACHER_OTHER, updatedByName: "O", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentAttendanceEditLogs.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentAttendanceEditLogs/sal_new`).set({
    attendanceDocId: "sa_1", schoolId: SCHOOL_1, session: "2026-2027", className: "5", section: "A", date: todayIso,
    editorUid: UID_TEACHER_SCOPED, editorName: "S", summary: "Marked", changes: [{ id: "stu_1" }], clientEditedAtMs: 1000, createdAt: ts,
  }));
  await probe("studentAttendanceEditLogs.update.OWNER", () => c.OWNER.doc(`${orgP}/studentAttendanceEditLogs/sal_1`).update({ summary: "X" }));

  // feeReceipts, schoolCertificates, cashBookEntries, cashBookAuditLogs
  await probe("feeReceipts.get.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/feeReceipts/rcpt_1`).get());
  await probe("feeReceipts.update_cancel.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_1`).update({
    status: "CANCELLED", cancelledAtMs: 2000, cancelledByUid: UID_S1_EDIT, cancelledByName: "S1E", cancelReason: "Wrong entry", updatedAt: ts,
  }));
  await probe("schoolCertificates.cancel_tc.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/schoolCertificates/cert_tc`).update({
    status: "CANCELLED", cancelledAtMs: 2000, cancelledByUid: UID_S1_EDIT, cancelledByName: "S1E", cancelReason: "Typo", updatedAt: ts,
  }));
  await probe("schoolCertificates.cancel_bon.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/schoolCertificates/cert_bon`).update({
    status: "CANCELLED", cancelledAtMs: 2000, cancelledByUid: UID_S1_EDIT, cancelledByName: "S1E", cancelReason: "Typo", updatedAt: ts,
  }));
  await probe("cashBookEntries.update_edit.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/cashBookEntries/cb_gen`).update({
    amount: 450, lastEditReason: "Corrected", updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("cashBookEntries.get_trp.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/cashBookEntries/cb_trp`).get());
  await probe("cashBookAuditLogs.get_trp.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/cashBookAuditLogs/cbal_trp`).get());

  // classDiaryEntries, classDiaryHistory, studentRemarks, remarkCategories, parentMeetings, gatePasses
  await probe("classDiaryEntries.get.TCHR_S", () => c.TCHR_S.doc(`${orgP}/classDiaryEntries/cd_1`).get());
  await probe("classDiaryEntries.get.TCHR_O", () => c.TCHR_O.doc(`${orgP}/classDiaryEntries/cd_1`).get());
  await probe("classDiaryEntries.update_author.TCHR_S", () => c.TCHR_S.doc(`${orgP}/classDiaryEntries/cd_1`).update({
    homework: "Ex 2 & 3", updatedByUid: UID_TEACHER_SCOPED, updatedByName: "Scoped", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("classDiaryHistory.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/classDiaryHistory/cdh_2`).set({
    schoolId: SCHOOL_1, session: "2026-2027", entryId: "cd_1", dateIso: todayIso, className: "5", section: "A", subjectName: "Maths",
    action: "EDITED", classwork: "Ex 1", homework: "Ex 2 & 3", note: "", previousClasswork: "Ex 1", previousHomework: "Ex 2", previousNote: "",
    actorUid: UID_TEACHER_SCOPED, actorName: "Scoped", timestampMs: 2000, createdAt: ts,
  }));

  await probe("studentRemarks.get.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarks/rem_1`).get());
  await probe("studentRemarks.get.TCHR_O", () => c.TCHR_O.doc(`${orgP}/studentRemarks/rem_1`).get());
  await probe("studentRemarks.update_followup.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarks/rem_1`).update({ // PM-3: teacherScopes deleted at stdCols L1368; TEACHER cannot bypass via studentRemarks:edit
    followUpCompleted: true, followUpCompletedNote: "Done", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("studentRemarkCategories.get.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarkCategories/${SCHOOL_1}`).get());
  await probe("studentRemarkCategories.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentRemarkCategories/${SCHOOL_1}`).update({
    categories: ["Discipline", "Academic"], updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("studentRemarkCategories.update.OWNER", () => c.OWNER.doc(`${orgP}/studentRemarkCategories/${SCHOOL_1}`).update({
    categories: ["Discipline", "Academic"], updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("parentMeetings.get_class.TCHR_S", () => c.TCHR_S.doc(`${orgP}/parentMeetings/pm_class`).get());
  await probe("parentMeetings.get_class.TCHR_O", () => c.TCHR_O.doc(`${orgP}/parentMeetings/pm_class`).get());
  await probe("parentMeetings.get_all.TCHR_S", () => c.TCHR_S.doc(`${orgP}/parentMeetings/pm_all`).get());
  await probe("gatePasses.get.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/gatePasses/gp_1`).get());
  await probe("gatePasses.update_cancel.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/gatePasses/gp_1`).update({
    status: "CANCELLED", cancelReason: "No", cancelledAtMs: 2000, cancelledByUid: UID_S1_EDIT, cancelledByName: "S1E", updatedAt: ts,
  }));
  await probe("gatePasses.update_cancel.OWNER", () => c.OWNER.doc(`${orgP}/gatePasses/gp_1`).update({
    status: "CANCELLED", cancelReason: "No", cancelledAtMs: 2000, cancelledByUid: UID_OWNER, cancelledByName: "Owner", updatedAt: ts,
  }));

  // schoolSignatures, schoolSignaturePrintConfigs, marksheetCounters, marksheetRegisters, subscription
  await probe("schoolSignatures.get.TCHR_S", () => c.TCHR_S.doc(`${orgP}/schoolSignatures/sig_1`).get());
  await probe("schoolSignatures.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/schoolSignatures/sig_1`).update({ active: false }));
  await probe("schoolSignatures.update.OWNER", () => c.OWNER.doc(`${orgP}/schoolSignatures/sig_1`).update({ active: false }));
  await probe("schoolSignaturePrintConfigs.get.TCHR_S", () => c.TCHR_S.doc(`${orgP}/schoolSignaturePrintConfigs/${SCHOOL_1}`).get());
  await probe("schoolSignaturePrintConfigs.update.OWNER", () => c.OWNER.doc(`${orgP}/schoolSignaturePrintConfigs/${SCHOOL_1}`).update({ configJson: "{\"v\":1}", updatedBy: UID_OWNER, updatedAt: ts }));

  await probe("marksheetCounters.list.S1_EDIT", () => c.S1_EDIT.collection(`${orgP}/marksheetCounters`).get());
  await probe("marksheetCounters.list.OWNER", () => c.OWNER.collection(`${orgP}/marksheetCounters`).get());
  await probe("marksheetCounters.update.OWNER", () => c.OWNER.doc(`${orgP}/marksheetCounters/mc_1`).update({ lastSequenceNo: 2, updatedAt: ts }));
  await probe("marksheetRegisters.list.S1_EDIT", () => c.S1_EDIT.collection(`${orgP}/marksheetRegisters`).get());
  await probe("marksheetRegisters.list.OWNER", () => c.OWNER.collection(`${orgP}/marksheetRegisters`).get());
  await probe("marksheetRegisters.update_reprint.OWNER", () => c.OWNER.doc(`${orgP}/marksheetRegisters/mr_1`).update({ reprintCount: 1, lastReprintedAtMs: 2000, updatedAt: ts }));

  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "OUTSIDER"]) {
    await probe(`subscription.get.${r}`, () => c[r].doc(`${orgP}/subscription/current`).get());
  }
  await probe("subscription.list.OWNER", () => c.OWNER.collection(`${orgP}/subscription`).get());
  await probe("subscription.update.OWNER", () => c.OWNER.doc(`${orgP}/subscription/current`).update({ activeChildCount: 2, countedAtMs: 2000, updatedAt: ts }));

  // childSummaries + parentLinkCodes + collectionGroup
  for (const r of ["GUARDIAN", "S1_EDIT", "S2_EDIT", "OUTSIDER", "ANON"]) {
    await probe(`childSummaries.get_active.${r}`, () => c[r].doc(`${orgP}/childSummaries/ch_active`).get());
    await probe(`childSummaries.get_left_valid.${r}`, () => c[r].doc(`${orgP}/childSummaries/ch_left_valid`).get());
    await probe(`childSummaries.get_left_exp.${r}`, () => c[r].doc(`${orgP}/childSummaries/ch_left_exp`).get());
  }
  await probe("childSummaries.get_missing.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/childSummaries/nonexistent_ch`).get());
  await probe("childSummaries.get_missing.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/nonexistent_ch`).get());
  await probe("childSummaries.collectionGroup.GUARDIAN", () => c.GUARDIAN.collectionGroup("childSummaries").where("guardianUids", "array-contains", UID_GUARDIAN).get());
  await probe("childSummaries.collectionGroup.OUTSIDER", () => c.OUTSIDER.collectionGroup("childSummaries").where("guardianUids", "array-contains", UID_OUTSIDER).get());
  await probe("parentLinkCodes.get.OUTSIDER", () => c.OUTSIDER.doc(`${orgP}/parentLinkCodes/ABCD2345`).get());
  await probe("parentLinkCodes.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/parentLinkCodes`).get());
  await probe("parentLinkCodes.list.OUTSIDER", () => c.OUTSIDER.collection(`${orgP}/parentLinkCodes`).get());

  // Guardian link redeem batch + self-unlink (use dedicated UID_GUARDIAN_NEW)
  {
    const batch = c.GUARDIAN_NEW.batch();
    batch.update(c.GUARDIAN_NEW.doc(`${orgP}/childSummaries/ch_active`), {
      guardianUids: [UID_GUARDIAN, UID_GUARDIAN_NEW],
      lastLinkCode: "ABCD2345",
      updatedAtMs: Date.now() - 1000,
    });
    batch.update(c.GUARDIAN_NEW.doc(`${orgP}/parentLinkCodes/ABCD2345`), { usesLeft: 2 });
    await probe("parent_link_redeem_batch.GUARDIAN_NEW", () => batch.commit());
  }
  await probe("childSummaries.guardian_unlink.GUARDIAN_NEW", () => c.GUARDIAN_NEW.doc(`${orgP}/childSummaries/ch_active`).update({
    guardianUids: [UID_GUARDIAN],
    updatedAtMs: Date.now() - 500,
  }));
  // M8 childSummaries additive fields & allow-list validation probes
  {
    const m8Now = Date.now() - 1000;
    const m8Rich = {
      schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
      childKey: "ch_m8_rich", childName: "Aarav", className: "5", section: "A", rollNo: 1,
      status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [UID_GUARDIAN],
      updatedAtMs: m8Now, publishedAtMs: m8Now, summaryHash: "0123456789abcdef", truncated: false,
      attendance: { monthIso: "2026-12", present: 2, absent: 0, leave: 0, recentDays: [{ date: "2026-12-09", status: "P" }] },
      fees: {
        totalDue: 1200, nextDueDate: "2026-12-15", lastReceipts: [], pendingMonths: ["Dec"],
        installments: [{ dueDate: "2026-12-15", amountPaise: 120000, paid: false }],
        policyNote: "Pay by 10th of every month.",
      },
      results: [{ examTitle: "UT1", totalObtained: 80, totalMax: 100, percent: 80, grade: "A", status: "PASS", subjects: [{ name: "Maths", obtained: 18, max: 20 }] }],
      notices: [{ id: "n1", date: "2026-12-09", title: "Sports Day", shortBody: "Bring sports shoes.", pinned: true }],
      diary: [{ date: "2026-12-09", subject: "Maths", shortText: "Ex 4.1", kind: "HOMEWORK", dueDate: "2026-12-10" }],
    };
    await probe("childSummaries.m8_rich_create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/childSummaries/ch_m8_rich`).set(m8Rich));
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(`${orgP}/childSummaries/ch_m8_rich`).set(m8Rich);
    });
    await probe("childSummaries.m8_rich_get.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m8_rich`).get());
    await probe("childSummaries.m8_unknown_fees_key.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m8_bad1`).set({
      ...m8Rich, childKey: "ch_m8_bad1", fees: { ...m8Rich.fees, phone: "9876543210" },
    }));
    await probe("childSummaries.m8_policy_note_too_long.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m8_bad2`).set({
      ...m8Rich, childKey: "ch_m8_bad2", fees: { ...m8Rich.fees, policyNote: "X".repeat(121) },
    }));
    await probe("childSummaries.m8_parent_content_update.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m8_rich`).update({
      publishedAtMs: Date.now(),
    }));
  }

  // studentInfo (TASK 1-KH): strictly staff with students/studentRegister access; guardians/outsiders denied
  for (const r of ["OWNER", "ADMIN", "S1_VIEW", "S1_EDIT", "S2_EDIT", "NONE", "GUARDIAN", "OUTSIDER", "ANON"]) {
    await probe(`studentInfo.get_existing.${r}`, () => c[r].doc(`${orgP}/studentInfo/stu_1`).get());
  }
  await probe("studentInfo.get_missing.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/studentInfo/stu_missing`).get());
  await probe("studentInfo.get_missing.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/studentInfo/stu_missing`).get());
  await probe("studentInfo.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/studentInfo`).where("schoolId", "==", SCHOOL_1).get());
  await probe("studentInfo.list.GUARDIAN", () => c.GUARDIAN.collection(`${orgP}/studentInfo`).where("schoolId", "==", SCHOOL_1).get());
  await probe("studentInfo.create.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/studentInfo/stu_2`).set({
    studentId: "stu_2", schoolId: SCHOOL_1,
    identityIds: { gender: "FEMALE", aadhaarLast4: "1234", aadhaarOnFile: true },
    updatedByUid: UID_S1_VIEW, updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentInfo.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentInfo/stu_2`).set({
    studentId: "stu_2", schoolId: SCHOOL_1,
    identityIds: { gender: "FEMALE", aadhaarLast4: "1234", aadhaarOnFile: true },
    updatedByUid: UID_S1_EDIT, updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentInfo.create.S2_EDIT_s1", () => c.S2_EDIT.doc(`${orgP}/studentInfo/stu_3`).set({
    studentId: "stu_3", schoolId: SCHOOL_1,
    identityIds: { gender: "MALE", aadhaarLast4: "9876", aadhaarOnFile: true },
    updatedByUid: UID_S2_EDIT, updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentInfo.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentInfo/stu_1`).delete());
  await probe("studentInfo.delete.OWNER", () => c.OWNER.doc(`${orgP}/studentInfo/stu_1`).delete());

  // TASK 1-G-B: Universal Stock + Student Document Tracker (7 new collections)
  for (const r of ["OWNER", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "GUARDIAN", "OUTSIDER"]) {
    await probe(`stockCategories.get.${r}`, () => c[r].doc(`${orgP}/stockCategories/scat_1`).get());
    await probe(`stockItems.get.${r}`, () => c[r].doc(`${orgP}/stockItems/sitm_1`).get());
    await probe(`stockSuppliers.get.${r}`, () => c[r].doc(`${orgP}/stockSuppliers/ssup_1`).get());
    await probe(`stockSettings.get.${r}`, () => c[r].doc(`${orgP}/stockSettings/${SCHOOL_1}`).get());
    await probe(`stockTransfers.get.${r}`, () => c[r].doc(`${orgP}/stockTransfers/sxfer_1`).get());
    await probe(`documentTypes.get.${r}`, () => c[r].doc(`${orgP}/documentTypes/dt_1`).get());
    await probe(`studentDocuments.get.${r}`, () => c[r].doc(`${orgP}/studentDocuments/stu_1`).get());
  }
  await probe("stockCategories.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockCategories/scat_2`).set({
    schoolId: SCHOOL_1, name: "Books", sortOrder: 2, active: true,
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockCategories.create.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/stockCategories/scat_3`).set({
    schoolId: SCHOOL_1, name: "Denied", sortOrder: 3, active: true,
    updatedByUid: UID_S1_VIEW, updatedByName: "S1V", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockItems.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockItems/sitm_2`).set({
    schoolId: SCHOOL_1, categoryId: "scat_1", name: "Tie", unit: "pcs",
    sellingPricePaise: 15000, defaultCostPaise: 9000, lowStockThreshold: 5,
    trackBySize: false, variants: [], feeLinkEnabled: true, feeHeadId: "",
    legacyCatalogueItemId: "", active: true,
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockSuppliers.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockSuppliers/ssup_2`).set({
    schoolId: SCHOOL_1, name: "New Supplier", phone: "9000022222", notes: "", active: true,
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockSettings.update_threshold.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockSettings/${SCHOOL_1}`).update({
    defaultLowStockThreshold: 8, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("stockSettings.toggle_negative.OWNER", () => c.OWNER.doc(`${orgP}/stockSettings/${SCHOOL_1}`).update({
    allowNegativeStock: true, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("stockTransfers.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockTransfers/sxfer_bad`).set({
    fromSchoolId: SCHOOL_1, toSchoolId: SCHOOL_2, itemId: "sitm_1", itemName: "Blazer",
    variantKey: "", variantLabel: "", quantity: 2, status: "PENDING",
    transferGroupId: "grp_bad", note: "",
    createdByUid: UID_S1_EDIT, createdByName: "S1E", createdAtMs: 2000,
    resolvedByUid: "", resolvedByName: "", resolvedAtMs: 0, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockTransfers.resolve.OWNER", () => c.OWNER.doc(`${orgP}/stockTransfers/sxfer_1`).update({
    status: "ACCEPTED", resolvedByUid: UID_OWNER, resolvedByName: "Owner", resolvedAtMs: 2000, updatedAt: ts,
  }));
  await probe("documentTypes.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/documentTypes/dt_2`).set({
    schoolId: SCHOOL_1, name: "Previous TC", required: true,
    applicableTo: "ALL", applicableClasses: [], hasExpiry: false, sortOrder: 2, active: true,
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("documentTypes.create.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/documentTypes/dt_3`).set({
    schoolId: SCHOOL_1, name: "Denied", required: true,
    applicableTo: "ALL", applicableClasses: [], hasExpiry: false, sortOrder: 3, active: true,
    updatedByUid: UID_S1_VIEW, updatedByName: "S1V", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentDocuments.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentDocuments/stu_2`).set({
    schoolId: SCHOOL_1, studentId: "stu_2", entries: {},
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentDocuments.create.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/studentDocuments/stu_3`).set({
    schoolId: SCHOOL_1, studentId: "stu_3", entries: {},
    updatedByUid: UID_GUARDIAN, updatedByName: "G", updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("studentDocuments.list.GUARDIAN", () => c.GUARDIAN.collection(`${orgP}/studentDocuments`).where("schoolId", "==", SCHOOL_1).get());
  await probe("studentDocuments.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentDocuments/stu_1`).update({
    entries: { dt_1: { status: "VERIFIED", updatedAtMs: 2000, updatedByUid: UID_S1_EDIT } },
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("studentDocuments.update.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/studentDocuments/stu_1`).update({
    entries: {}, updatedByUid: UID_S1_VIEW, updatedByName: "S1V", updatedAtMs: 2000, updatedAt: ts,
  }));

  // TASK 1-G-A: feePolicy + feeReceipts (with policySnapshot & concession approval)
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "GUARDIAN", "OUTSIDER"]) {
    await probe(`feePolicy.get.${r}`, () => c[r].doc(`${orgP}/feePolicy/${SCHOOL_1}`).get());
  }
  await probe("feePolicy.list.S1_VIEW", () => c.S1_VIEW.collection(`${orgP}/feePolicy`).where("schoolId", "==", SCHOOL_1).get());
  await probe("feePolicy.list.GUARDIAN", () => c.GUARDIAN.collection(`${orgP}/feePolicy`).where("schoolId", "==", SCHOOL_1).get());
  await probe("feePolicy.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feePolicy/${SCHOOL_1}`).update({
    policyRevision: 2, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("feePolicy.update.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/feePolicy/${SCHOOL_1}`).update({
    policyRevision: 3, updatedByUid: UID_S1_VIEW, updatedByName: "S1V", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("feePolicy.create_s2.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feePolicy/${SCHOOL_2}`).set({
    schoolId: SCHOOL_2, schemaVersion: 1, policyRevision: 1,
    effectiveFromDateIso: "", roundingMode: "UP",
    lateFinePolicy: {}, installmentPolicy: {}, siblingDiscountPolicy: {}, concessionPolicy: {}, oneTimeAdmissionPolicy: {},
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("feePolicy.create_s2.OWNER", () => c.OWNER.doc(`${orgP}/feePolicy/${SCHOOL_2}`).set({
    schoolId: SCHOOL_2, schemaVersion: 1, policyRevision: 1,
    effectiveFromDateIso: "", roundingMode: "UP",
    lateFinePolicy: {}, installmentPolicy: {}, siblingDiscountPolicy: {}, concessionPolicy: {}, oneTimeAdmissionPolicy: {},
    updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("feePolicy.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feePolicy/${SCHOOL_2}`).delete());
  await probe("feePolicy.delete.OWNER", () => c.OWNER.doc(`${orgP}/feePolicy/${SCHOOL_2}`).delete());

  const makeRcpt = (uid, name, concAmt, apprUid, apprName, extra = {}) => ({
    schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav", className: "5", section: "A",
    sequenceNo: 2, studentAdmNo: "A1", fatherName: "F", rollNo: 1, status: "ISSUED",
    receiptNumber: "RCP-002", deviceNodeCode: "D1", receiptDateIso: todayIso,
    lineItems: [{ id: "l1", amount: 1000 }], totalBeforeConcession: 1000,
    concessionMode: concAmt > 0 ? "RUPEES" : "NONE", concessionScope: "WHOLE_RECEIPT",
    concessionTargetLineId: "", concessionInputValue: concAmt, concessionAmount: concAmt,
    concessionRemark: concAmt > 0 ? "Sibling" : "", concessionGivenByUid: uid, concessionGivenByName: name,
    concessionApprovedByAdminUid: apprUid, concessionApprovedByAdminName: apprName,
    netPayableAmount: 1000 - concAmt, amountPaid: 1000 - concAmt, balanceDueOnReceipt: 0,
    paymentMode: "CASH", paymentNote: "", receivedByUid: uid, receivedByName: name, issuedAtMs: 2000,
    cancelledAtMs: 0, cancelledByUid: "", cancelledByName: "", cancelReason: "",
    createdAt: ts, updatedAt: ts, ...extra,
  });
  await probe("feeReceipts.create_snap.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_snap`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 100, "", "", { policySnapshot: { policyRevision: 1, roundingMode: "NEAREST" } })
  ));
  await probe("feeReceipts.create_high_conc_no_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_hc_bad`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 300, "", "")
  ));
  await probe("feeReceipts.create_high_conc_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_hc_ok`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 300, UID_OWNER, "Owner")
  ));
  await probe("feeReceipts.create_high_conc.OWNER", () => c.OWNER.doc(`${orgP}/feeReceipts/rcpt_hc_own`).set(
    makeRcpt(UID_OWNER, "Owner", 400, "", "")
  ));

  // stockTransactions new txTypes & stockTransfers valid owner flow
  const makeStkTx = (uid, name, txType, qty, extra = {}) => ({
    schoolId: SCHOOL_1, session: "2026-2027", itemId: "sitm_1", itemName: "Blazer",
    txType, dateIso: todayIso, quantityDelta: qty, unitCostRs: 800, totalCostRs: 800,
    supplier: "", reason: "Test reason", createdByUid: uid, createdByName: name, createdAtMs: 2000,
    createdAt: ts, ...extra,
  });
  await probe("stockTransactions.create_issue.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockTransactions/stx_iss`).set(
    makeStkTx(UID_S1_EDIT, "S1E", "ISSUE", -1, { studentId: "stu_1", unitPricePaise: 120000, totalPaise: 120000 })
  ));
  await probe("stockTransactions.create_xfer_out.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/stockTransactions/stx_xout_bad`).set(
    makeStkTx(UID_S1_EDIT, "S1E", "TRANSFER_OUT", -1, { transferGroupId: "grp_1", counterpartySchoolId: SCHOOL_2 })
  ));
  await probe("stockTransactions.create_xfer_out.OWNER", () => c.OWNER.doc(`${orgP}/stockTransactions/stx_xout_ok`).set(
    makeStkTx(UID_OWNER, "Owner", "TRANSFER_OUT", -1, { transferGroupId: "grp_1", counterpartySchoolId: SCHOOL_2 })
  ));
  await probe("stockTransfers.create_valid.OWNER", () => c.OWNER.doc(`${orgP}/stockTransfers/sxfer_ok`).set({
    fromSchoolId: SCHOOL_1, toSchoolId: SCHOOL_2, itemId: "sitm_1", itemName: "Blazer",
    variantKey: "", quantity: 2, unitCostPaise: 80000, transferGroupId: "grp_ok", note: "",
    status: "PENDING", createdByUid: UID_OWNER, createdByName: "Owner", createdAtMs: 2000,
    resolvedByUid: "", resolvedByName: "", resolvedAtMs: 0, createdAt: ts, updatedAt: ts,
  }));
  await probe("stockTransfers.resolve_valid.OWNER", () => c.OWNER.doc(`${orgP}/stockTransfers/sxfer_valid`).update({
    status: "ACCEPTED", resolvedByUid: UID_OWNER, resolvedByName: "Owner", resolvedAtMs: 2000, updatedAt: ts,
  }));

  // TASK M6: Privacy & DPDP Readiness probes
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "GUARDIAN", "OUTSIDER"]) {
    await probe(`privacyProfile.get.${r}`, () => c[r].doc(`${orgP}/privacyProfile/${SCHOOL_1}`).get());
    await probe(`retentionSettings.get.${r}`, () => c[r].doc(`${orgP}/retentionSettings/${SCHOOL_1}`).get());
    await probe(`consentRecords.get.${r}`, () => c[r].doc(`${orgP}/consentRecords/stu_1`).get());
    await probe(`dataRequests.get.${r}`, () => c[r].doc(`${orgP}/dataRequests/dreq_1`).get());
    await probe(`incidentLog.get.${r}`, () => c[r].doc(`${orgP}/incidentLog/inc_1`).get());
  }
  await probe("privacyProfile.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/privacyProfile/${SCHOOL_1}`).update({
    responseTimePromiseDays: 10, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("privacyProfile.update.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/privacyProfile/${SCHOOL_1}`).update({
    responseTimePromiseDays: 10, updatedByUid: UID_S1_VIEW, updatedByName: "S1V", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("retentionSettings.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/retentionSettings/${SCHOOL_1}`).update({
    rules: { STUDENT_BASIC: { action: "KEEP", afterYears: 0, enabled: false } },
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("consentRecords.update.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/consentRecords/stu_1`).update({
    entries: { p1: { status: "GIVEN" } }, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("consentRecords.update.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/consentRecords/stu_1`).update({
    entries: {}, updatedByUid: UID_GUARDIAN, updatedByName: "G", updatedAtMs: 2000, updatedAt: ts,
  }));
  await probe("dataRequests.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/dataRequests/dreq_2`).set({
    schoolId: SCHOOL_1, type: "CORRECTION", studentId: "stu_1", studentDisplayName: "Aarav",
    requestedByName: "Mother", requestedByRelation: "Mother", receivedDateIso: todayIso,
    channel: "IN_PERSON", details: "Fix DOB", dueDateIso: "", status: "OPEN", resolutionNote: "",
    handledByUid: UID_S1_EDIT, handledByName: "S1E", closedDateIso: "",
    updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("incidentLog.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/incidentLog/inc_2`).set({
    schoolId: SCHOOL_1, discoveredDateIso: todayIso, whatHappened: "Lost sheet",
    affectedCategories: ["STUDENT_BASIC"], approxStudentCount: 1, containmentSteps: "Found",
    reportedToAuthority: false, authorityReportedDateIso: "", reportedToParents: false,
    parentsReportedDateIso: "", status: "OPEN",
    updatedByUid: UID_S1_EDIT, updatedByName: "S1E", updatedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("feeReceipts.anonymise.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_1`).update({
    studentName: "Former student #tu_1", fatherName: "",
  }));
  await probe("feeReceipts.anonymise.OWNER", () => c.OWNER.doc(`${orgP}/feeReceipts/rcpt_1`).update({
    studentName: "Former student #tu_1", fatherName: "",
  }));
  await probe("childSummaries.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/childSummaries/ch_left_exp`).delete());
  await probe("childSummaries.delete.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_left_exp`).delete());

  // ============================================================================
  // EXTENDED PROBES (RULES-SLIM-3): M4 Curriculum, M5 Library, M8 Caps, C1 Codes,
  // M6 DPDP, FeePolicy, Stock*, DocumentTypes/StudentDocuments x full role matrix
  // ============================================================================
  const EXT_ROLES = [
    "OWNER", "ADMIN", "ACADEMIC_MGR", "LIBRARIAN", "FEE_CLERK",
    "TCHR_S", "TCHR_O", "S1_VIEW", "S2_EDIT", "PENDING",
    "OUTSIDER", "NON_GUARDIAN", "GUARDIAN", "CROSS_ORG", "ANON",
  ];

  // A. Curriculum (M4): curriculumPlans, curriculumTemplates, curriculumSettings
  const sampleCh1 = [{ id: "ch_1", order: 1, title: "Ch 1", topics: ["T1"], plannedStartDate: "2026-04-01", plannedEndDate: "2026-04-15", plannedPeriods: 6 }];
  const makeCurrPlan = (uid, ov = {}) => ({
    schoolId: SCHOOL_1, session: "2026-2027", className: "5", subjectName: "English",
    chapters: sampleCh1, progressByChapterId: {},
    updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts, ...ov,
  });
  for (const r of EXT_ROLES) {
    await probe(`ext.curriculumPlans.get.${r}`, () => c[r].doc(`${orgP}/curriculumPlans/curr_p1`).get());
    await probe(`ext.curriculumPlans.get_other_sub.${r}`, () => c[r].doc(`${orgP}/curriculumPlans/curr_p_other`).get());
    await probe(`ext.curriculumPlans.list.${r}`, () => c[r].collection(`${orgP}/curriculumPlans`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.curriculumTemplates.get.${r}`, () => c[r].doc(`${orgP}/curriculumTemplates/tpl_1`).get());
    await probe(`ext.curriculumTemplates.list.${r}`, () => c[r].collection(`${orgP}/curriculumTemplates`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.curriculumSettings.get.${r}`, () => c[r].doc(`${orgP}/curriculumSettings/${SCHOOL_1}`).get());
    await probe(`ext.curriculumSettings.list.${r}`, () => c[r].collection(`${orgP}/curriculumSettings`).where("schoolId", "==", SCHOOL_1).get());
  }
  await probe("ext.curriculumPlans.create.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumPlans/curr_am`).set(makeCurrPlan(UID_ACADEMIC_MGR)));
  await probe("ext.curriculumPlans.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumPlans/curr_ts`).set(makeCurrPlan(UID_TEACHER_SCOPED)));
  await probe("ext.curriculumPlans.create.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/curriculumPlans/curr_fc`).set(makeCurrPlan(UID_FEE_CLERK)));
  await probe("ext.curriculumPlans.create.OVER60_OWNER", () => c.OWNER.doc(`${orgP}/curriculumPlans/curr_61`).set(makeCurrPlan(UID_OWNER, { chapters: Array.from({ length: 61 }, (_, i) => ({ id: `c${i}` })) })));
  await probe("ext.curriculumPlans.update_progress.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumPlans/curr_p1`).update({
    progressByChapterId: { ch_1: { status: "COMPLETED" } }, updatedByUid: UID_TEACHER_SCOPED, updatedByName: "S", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumPlans.update_chapters_forbid.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumPlans/curr_p1`).update({
    chapters: sampleCh1, updatedByUid: UID_TEACHER_SCOPED, updatedByName: "S", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumPlans.update_progress_unassigned.TCHR_O", () => c.TCHR_O.doc(`${orgP}/curriculumPlans/curr_p1`).update({
    progressByChapterId: { ch_1: { status: "COMPLETED" } }, updatedByUid: UID_TEACHER_OTHER, updatedByName: "O", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumPlans.update_classname_forbid.OWNER", () => c.OWNER.doc(`${orgP}/curriculumPlans/curr_p1`).update({
    className: "9", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumPlans.update_valid.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumPlans/curr_p1`).update({
    chapters: sampleCh1, updatedByUid: UID_ACADEMIC_MGR, updatedByName: "AM", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.curriculumPlans.delete.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumPlans/curr_p_del`).delete());
  await probe("ext.curriculumPlans.delete.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumPlans/curr_p_del`).delete());

  await probe("ext.curriculumTemplates.create.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumTemplates/tpl_am`).set({
    schoolId: SCHOOL_1, name: "AM Tpl", subjectName: "Eng", description: "", chapters: sampleCh1,
    updatedByUid: UID_ACADEMIC_MGR, updatedByName: "AM", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("ext.curriculumTemplates.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumTemplates/tpl_ts`).set({
    schoolId: SCHOOL_1, name: "TS Tpl", subjectName: "Maths", description: "", chapters: sampleCh1,
    updatedByUid: UID_TEACHER_SCOPED, updatedByName: "S", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts,
  }));
  await probe("ext.curriculumTemplates.update_school_forbid.OWNER", () => c.OWNER.doc(`${orgP}/curriculumTemplates/tpl_1`).update({
    schoolId: SCHOOL_2, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumTemplates.delete.TCHR_S", () => c.TCHR_S.doc(`${orgP}/curriculumTemplates/tpl_del`).delete());
  await probe("ext.curriculumTemplates.delete.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumTemplates/tpl_del`).delete());

  await probe("ext.curriculumSettings.update.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumSettings/${SCHOOL_1}`).update({
    slightlyBehindPct: 15, behindPct: 30, updatedByUid: UID_ACADEMIC_MGR, updatedByName: "AM", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumSettings.update_invalid_pct.OWNER", () => c.OWNER.doc(`${orgP}/curriculumSettings/${SCHOOL_1}`).update({
    slightlyBehindPct: 30, behindPct: 20, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2000, updatedAt: ts,
  }));
  await probe("ext.curriculumSettings.delete.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/curriculumSettings/${SCHOOL_1}`).delete());

  // B. Library (M5): libraryBooks, libraryLoans, librarySettings
  for (const r of EXT_ROLES) {
    await probe(`ext.libraryBooks.get.${r}`, () => c[r].doc(`${orgP}/libraryBooks/libb_1`).get());
    await probe(`ext.libraryBooks.list.${r}`, () => c[r].collection(`${orgP}/libraryBooks`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.libraryLoans.get.${r}`, () => c[r].doc(`${orgP}/libraryLoans/libl_1`).get());
    await probe(`ext.libraryLoans.list.${r}`, () => c[r].collection(`${orgP}/libraryLoans`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.librarySettings.get.${r}`, () => c[r].doc(`${orgP}/librarySettings/${SCHOOL_1}`).get());
    await probe(`ext.librarySettings.list.${r}`, () => c[r].collection(`${orgP}/librarySettings`).where("schoolId", "==", SCHOOL_1).get());
  }
  const makeLibBook = (uid, ov = {}) => ({
    schoolId: SCHOOL_1, title: "Gitanjali", author: "Tagore", pricePaise: 15000,
    copies: [{ accessionNumber: "LIB-0010", status: "AVAILABLE", activeLoanId: "", shelfLocation: "B1", conditionNote: "" }],
    activeLoanByAccession: {}, archived: false, hasHistory: false, totalIssuesCount: 0,
    meta: { publisher: "P", edition: "1", isbn: "", language: "Eng", category: "Poetry", shelfLocation: "B1", notes: "" },
    updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts, ...ov,
  });
  await probe("ext.libraryBooks.create.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_lib`).set(makeLibBook(UID_LIBRARIAN)));
  await probe("ext.libraryBooks.create.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/libraryBooks/libb_fc`).set(makeLibBook(UID_FEE_CLERK)));
  await probe("ext.libraryBooks.create.TCHR_S", () => c.TCHR_S.doc(`${orgP}/libraryBooks/libb_ts`).set(makeLibBook(UID_TEACHER_SCOPED)));
  await probe("ext.libraryBooks.update.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_1`).update({
    title: "Panchatantra Rev", updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.libraryBooks.update_school_forbid.OWNER", () => c.OWNER.doc(`${orgP}/libraryBooks/libb_1`).update({
    schoolId: SCHOOL_2, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.libraryBooks.delete_hist.OWNER", () => c.OWNER.doc(`${orgP}/libraryBooks/libb_hist`).delete());
  await probe("ext.libraryBooks.delete.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/libraryBooks/libb_del`).delete());
  await probe("ext.libraryBooks.delete.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_del`).delete());

  // Library Loans batch create (G9 lock) + double issue + archived + update + fee clerk + delete
  const makeLibLoan = (uid, acc = "LIB-0001", bookId = "libb_1", ov = {}) => ({
    schoolId: SCHOOL_1, bookId, bookTitle: "Panchatantra", accessionNumber: acc,
    borrowerType: "STUDENT", borrowerId: "stu_1", borrowerName: "Aarav",
    issueDateIso: "2026-05-01", dueDateIso: "2026-05-08", renewCount: 0, status: "ISSUED",
    fineDuePaise: 0, finePaidPaise: 0, fineStatus: "NONE", fineReceiptId: "",
    meta: { borrowerClass: "5", borrowerSection: "A", borrowerRollOrCode: "1", borrowerPhone: "900", returnDateIso: "", returnCondition: "", fineReceiptNo: "", fineNote: "", issuedByUid: uid, issuedByName: "U", returnedByUid: "", returnedByName: "" },
    updatedByUid: uid, updatedByName: "U", clientEditedAtMs: 2000, createdAt: ts, updatedAt: ts, ...ov,
  });
  await probe("ext.libraryLoans.create_nolock.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_nolock`).set(makeLibLoan(UID_LIBRARIAN)));
  {
    const b = c.LIBRARIAN.batch();
    b.set(c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_batch_ok`), makeLibLoan(UID_LIBRARIAN, "LIB-0001", "libb_1"));
    b.update(c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_1`), {
      activeLoanByAccession: { "LIB-0002": "libl_1", "LIB-0001": "libl_batch_ok" },
      hasHistory: true, totalIssuesCount: 1,
      updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2002, updatedAt: ts,
    });
    await probe("ext.libraryLoans.issue_batch.LIBRARIAN", () => b.commit());
  }
  {
    const b = c.LIBRARIAN.batch();
    b.set(c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_double`), makeLibLoan(UID_LIBRARIAN, "LIB-0002", "libb_1"));
    b.update(c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_1`), {
      activeLoanByAccession: { "LIB-0002": "libl_double", "LIB-0001": "libl_batch_ok" },
      updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2003, updatedAt: ts,
    });
    await probe("ext.libraryLoans.double_issue.LIBRARIAN", () => b.commit());
  }
  {
    const b = c.LIBRARIAN.batch();
    b.set(c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_arch`), makeLibLoan(UID_LIBRARIAN, "LIB-0001", "libb_arch"));
    b.update(c.LIBRARIAN.doc(`${orgP}/libraryBooks/libb_arch`), {
      activeLoanByAccession: { "LIB-0001": "libl_arch" },
      updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2003, updatedAt: ts,
    });
    await probe("ext.libraryLoans.archived_issue.LIBRARIAN", () => b.commit());
  }
  await probe("ext.libraryLoans.update_renew.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_1`).update({
    renewCount: 1, dueDateIso: "2026-05-15", updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2003, updatedAt: ts,
  }));
  await probe("ext.libraryLoans.update_acc_forbid.OWNER", () => c.OWNER.doc(`${orgP}/libraryLoans/libl_1`).update({
    accessionNumber: "LIB-9999", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2003, updatedAt: ts,
  }));
  await probe("ext.libraryLoans.fine_settle.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/libraryLoans/libl_fee`).update({
    fineStatus: "PAID", finePaidPaise: 5000, fineReceiptId: "rcpt_1",
    meta: { borrowerClass: "5", borrowerSection: "A", borrowerRollOrCode: "1", borrowerPhone: "900", returnDateIso: "", returnCondition: "", fineReceiptNo: "R-1", fineNote: "Paid", issuedByUid: UID_OWNER, issuedByName: "Owner", returnedByUid: "", returnedByName: "" },
    updatedByUid: UID_FEE_CLERK, updatedByName: "FC", clientEditedAtMs: 2004, updatedAt: ts,
  }));
  await probe("ext.libraryLoans.update_status_forbid.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/libraryLoans/libl_1`).update({
    status: "RETURNED", updatedByUid: UID_FEE_CLERK, updatedByName: "FC", clientEditedAtMs: 2004, updatedAt: ts,
  }));
  await probe("ext.libraryLoans.delete_active.OWNER", () => c.OWNER.doc(`${orgP}/libraryLoans/libl_1`).delete());
  await probe("ext.libraryLoans.delete_with_fine.OWNER", () => c.OWNER.doc(`${orgP}/libraryLoans/libl_del_fine`).delete());
  await probe("ext.libraryLoans.delete_clean.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/libraryLoans/libl_del_ok`).delete());
  await probe("ext.libraryLoans.delete_clean.OWNER", () => c.OWNER.doc(`${orgP}/libraryLoans/libl_del_ok`).delete());

  await probe("ext.librarySettings.update.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/librarySettings/${SCHOOL_1}`).update({
    studentLoanDays: 10, updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.librarySettings.update_forbid_days.OWNER", () => c.OWNER.doc(`${orgP}/librarySettings/${SCHOOL_1}`).update({
    studentLoanDays: 0, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.librarySettings.delete.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/librarySettings/${SCHOOL_1}`).delete());

  // C. childSummaries (M8 caps, forbidden fields, truncated, roles) + parentLinkCodes edge cases
  const m8NowExt = Date.now() - 1000;
  const makeM8AtCaps = (childKey, ov = {}) => ({
    schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
    childKey, childName: "Aarav", className: "5", section: "A", rollNo: 1,
    status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [UID_GUARDIAN],
    updatedAtMs: m8NowExt, publishedAtMs: m8NowExt, summaryHash: "0123456789abcdef01", truncated: true,
    photoUrl: "https://example.com/a.jpg", lastLinkCode: "EXTC2345",
    nextEvent: { title: "PTM", date: "2026-12-20", kind: "EVENT" },
    transport: { route: "North", stop: "Gate", mode: "BOTH" },
    attendance: {
      monthIso: "2026-12", present: 20, absent: 1, leave: 0,
      recentDays: Array.from({ length: 31 }, (_, i) => ({ date: `2026-12-${String((i % 28) + 1).padStart(2, "0")}`, status: "P" })),
    },
    fees: {
      totalDue: 1200, nextDueDate: "2026-12-15",
      lastReceipts: Array.from({ length: 10 }, (_, i) => ({ receiptNumber: `R-${i}`, dateIso: "2026-12-01", paidPaise: 10000 })),
      pendingMonths: Array.from({ length: 18 }, (_, i) => `M${i}`),
      lateFinePaise: 5000, nextInstallmentDueDate: "2026-12-20", nextInstallmentAmountPaise: 60000,
      installments: Array.from({ length: 12 }, (_, i) => ({ dueDate: "2026-12-15", amountPaise: 10000, paid: i < 2 })),
      policyNote: "N".repeat(120),
    },
    results: Array.from({ length: 5 }, (_, i) => ({ examTitle: `E${i}`, totalObtained: 80, totalMax: 100, percent: 80, grade: "A", status: "PASS", subjects: [{ name: "Maths", obtained: 18, max: 20 }] })),
    notices: Array.from({ length: 10 }, (_, i) => ({ id: `n${i}`, date: "2026-12-09", title: `T${i}`, shortBody: "B", pinned: false })),
    diary: Array.from({ length: 10 }, (_, i) => ({ date: "2026-12-09", subject: `S${i}`, shortText: "HW", kind: "HOMEWORK", dueDate: "2026-12-10" })),
    ...ov,
  });
  for (const r of EXT_ROLES) {
    await probe(`ext.childSummaries.get_ext.${r}`, () => c[r].doc(`${orgP}/childSummaries/ch_ext`).get());
    await probe(`ext.parentLinkCodes.get_ext.${r}`, () => c[r].doc(`${orgP}/parentLinkCodes/EXTC2345`).get());
    await probe(`ext.parentLinkCodes.list.${r}`, () => c[r].collection(`${orgP}/parentLinkCodes`).where("schoolId", "==", SCHOOL_1).get());
  }
  await probe("ext.childSummaries.list.GUARDIAN", () => c.GUARDIAN.collection(`${orgP}/childSummaries`).where("schoolId", "==", SCHOOL_1).where("guardianUids", "array-contains", UID_GUARDIAN).get());
  await probe("ext.childSummaries.list.NON_GUARDIAN", () => c.NON_GUARDIAN.collection(`${orgP}/childSummaries`).where("schoolId", "==", SCHOOL_1).get());
  await probe("ext.childSummaries.collectionGroup.NON_GUARDIAN", () => c.NON_GUARDIAN.collectionGroup("childSummaries").where("guardianUids", "array-contains", UID_NON_GUARDIAN).get());
  await probe("ext.childSummaries.create_caps_ok.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_caps_ok`).set(makeM8AtCaps("ch_caps_ok")));
  await probe("ext.childSummaries.create_over_recentDays.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_ov1`).set(makeM8AtCaps("ch_ov1", { attendance: { ...makeM8AtCaps("x").attendance, recentDays: Array.from({ length: 32 }, () => ({ date: "2026-12-01", status: "P" })) } })));
  await probe("ext.childSummaries.create_over_receipts.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_ov2`).set(makeM8AtCaps("ch_ov2", { fees: { ...makeM8AtCaps("x").fees, lastReceipts: Array.from({ length: 11 }, () => ({ receiptNumber: "R" })) } })));
  await probe("ext.childSummaries.create_over_installments.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_ov3`).set(makeM8AtCaps("ch_ov3", { fees: { ...makeM8AtCaps("x").fees, installments: Array.from({ length: 13 }, () => ({ dueDate: "2026-12-15" })) } })));
  await probe("ext.childSummaries.create_over_results.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_ov4`).set(makeM8AtCaps("ch_ov4", { results: Array.from({ length: 6 }, () => ({ examTitle: "E" })) })));
  await probe("ext.childSummaries.create_over_diary.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_ov5`).set(makeM8AtCaps("ch_ov5", { diary: Array.from({ length: 11 }, () => ({ date: "2026-12-09" })) })));
  await probe("ext.childSummaries.create_forbidden_pii.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_pii`).set(makeM8AtCaps("ch_pii", { mobile: "9000000000" })));
  await probe("ext.childSummaries.create_forbid.FEE_CLERK_ok", () => c.FEE_CLERK.doc(`${orgP}/childSummaries/ch_fc`).set(makeM8AtCaps("ch_fc")));
  await probe("ext.childSummaries.create_forbid.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/childSummaries/ch_lib`).set(makeM8AtCaps("ch_lib")));

  // M9 additive curriculum + library probes
  const m9ValidBlocks = {
    curriculum: [
      { subject: "Mathematics", completedChapters: 4, totalChapters: 8, percentDone: 50, nextChapterTitle: "Fractions", nextPlannedEnd: "2026-12-20" },
      { subject: "Hindi", completedChapters: 6, totalChapters: 6, percentDone: 100 },
    ],
    library: {
      openLoans: [{ title: "Wings of Fire", dueDate: "2026-12-05", overdue: true }],
      openCount: 1,
      overdueCount: 1,
      pendingFinePaise: 500,
    },
  };
  await probe("ext.childSummaries.create_m9_rich.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_ok`).set(makeM8AtCaps("ch_m9_ok", m9ValidBlocks)));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`${orgP}/childSummaries/ch_m9_ok`).set(makeM8AtCaps("ch_m9_ok", m9ValidBlocks));
  });
  await probe("ext.childSummaries.update_m9_rich.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/childSummaries/ch_m9_ok`).set(makeM8AtCaps("ch_m9_ok", { ...m9ValidBlocks, summaryHash: "112233445566778899" })));
  await probe("ext.childSummaries.create_m9_rich.ACADEMIC_MGR", () => c.ACADEMIC_MGR.doc(`${orgP}/childSummaries/ch_m9_am`).set(makeM8AtCaps("ch_m9_am", m9ValidBlocks)));
  await probe("ext.childSummaries.create_m9_rich.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/childSummaries/ch_m9_vw`).set(makeM8AtCaps("ch_m9_vw", m9ValidBlocks)));
  await probe("ext.childSummaries.create_m9_rich.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m9_gd`).set(makeM8AtCaps("ch_m9_gd", m9ValidBlocks)));
  await probe("ext.childSummaries.get_m9_rich.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m9_ok`).get());
  await probe("ext.childSummaries.get_m9_rich.NON_GUARDIAN", () => c.NON_GUARDIAN.doc(`${orgP}/childSummaries/ch_m9_ok`).get());
  await probe("ext.childSummaries.update_m9_content.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m9_ok`).update({ curriculum: [] }));
  await probe("ext.childSummaries.create_m9_over_curriculum.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_ovc`).set(makeM8AtCaps("ch_m9_ovc", {
    curriculum: Array.from({ length: 13 }, (_, i) => ({ subject: `S${i}`, completedChapters: 0, totalChapters: 1, percentDone: 0 })),
  })));
  await probe("ext.childSummaries.create_m9_bad_percent.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_bp`).set(makeM8AtCaps("ch_m9_bp", {
    curriculum: [{ subject: "Math", completedChapters: 1, totalChapters: 1, percentDone: 101 }],
  })));
  await probe("ext.childSummaries.create_m9_forbid_curr_key.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_fck`).set(makeM8AtCaps("ch_m9_fck", {
    curriculum: [{ subject: "Math", completedChapters: 1, totalChapters: 2, percentDone: 50, teacherNote: "secret" }],
  })));
  await probe("ext.childSummaries.create_m9_over_loans.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_ovl`).set(makeM8AtCaps("ch_m9_ovl", {
    library: {
      openLoans: Array.from({ length: 6 }, (_, i) => ({ title: `B${i}`, dueDate: "2026-12-20", overdue: false })),
      openCount: 6,
      overdueCount: 0,
    },
  })));
  await probe("ext.childSummaries.create_m9_forbid_loan_key.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_flk`).set(makeM8AtCaps("ch_m9_flk", {
    library: { openLoans: [{ title: "B1", dueDate: "2026-12-20", overdue: false, accessionNumber: "ACC-1" }], openCount: 1, overdueCount: 0 },
  })));
  await probe("ext.childSummaries.create_m9_forbid_lib_key.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_flib`).set(makeM8AtCaps("ch_m9_flib", {
    library: { openLoans: [], openCount: 0, overdueCount: 0, borrowerName: "Aarav" },
  })));
  await probe("ext.childSummaries.create_m9_bad_overdue.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_bo`).set(makeM8AtCaps("ch_m9_bo", {
    library: { openLoans: [], openCount: 1, overdueCount: 2 },
  })));
  await probe("ext.childSummaries.create_m9_neg_fine.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m9_nf`).set(makeM8AtCaps("ch_m9_nf", {
    library: { openLoans: [], openCount: 0, overdueCount: 0, pendingFinePaise: -1 },
  })));

  // parentLinkCodes create, invalid redeem, revoke, delete
  await probe("ext.parentLinkCodes.create.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/parentLinkCodes/NEWC2345`).set({
    code: "NEWC2345", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_ext",
    expiresAtMs: Date.now() + 86400000, usesLeft: 2, maxUses: 4, revoked: false, createdBy: UID_FEE_CLERK, createdAtMs: m8NowExt,
  }));
  await probe("ext.parentLinkCodes.create.ADMIN", () => c.ADMIN.doc(`${orgP}/parentLinkCodes/NEWC2346`).set({
    code: "NEWC2346", orgId: ORG_ID, schoolId: SCHOOL_1, childKey: "ch_ext",
    expiresAtMs: Date.now() + 86400000, usesLeft: 2, maxUses: 4, revoked: false, createdBy: UID_ADMIN, createdAtMs: m8NowExt,
  }));
  for (const [label, codeId] of [["expired", "EXP23456"], ["revoked", "REV23456"]]) {
    const b = c.NON_GUARDIAN.batch();
    b.update(c.NON_GUARDIAN.doc(`${orgP}/childSummaries/ch_ext`), { guardianUids: [UID_GUARDIAN, UID_NON_GUARDIAN], lastLinkCode: codeId, updatedAtMs: m8NowExt });
    b.update(c.NON_GUARDIAN.doc(`${orgP}/parentLinkCodes/${codeId}`), { usesLeft: 1 });
    await probe(`ext.parentLinkCodes.redeem_${label}.NON_GUARDIAN`, () => b.commit());
  }
  {
    const b = c.NON_GUARDIAN.batch();
    b.update(c.NON_GUARDIAN.doc(`${orgP}/childSummaries/ch_ext`), { guardianUids: [UID_GUARDIAN, UID_NON_GUARDIAN], lastLinkCode: "EXTC2345", updatedAtMs: m8NowExt });
    b.update(c.NON_GUARDIAN.doc(`${orgP}/parentLinkCodes/EXTC2345`), { usesLeft: 0 });
    await probe("ext.parentLinkCodes.redeem_bad_decrement.NON_GUARDIAN", () => b.commit());
  }
  await probe("ext.parentLinkCodes.revoke.ADMIN", () => c.ADMIN.doc(`${orgP}/parentLinkCodes/EXTC2345`).update({ revoked: true, usesLeft: 0 }));
  await probe("ext.parentLinkCodes.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/parentLinkCodes/NEWC2346`).delete());
  await probe("ext.parentLinkCodes.delete.OWNER", () => c.OWNER.doc(`${orgP}/parentLinkCodes/NEWC2346`).delete());

  // D. DPDP Collections (privacyProfile, retentionSettings, consentRecords, dataRequests, incidentLog)
  for (const r of EXT_ROLES) {
    for (const [col, id] of [
      ["privacyProfile", SCHOOL_1],
      ["retentionSettings", SCHOOL_1],
      ["consentRecords", "stu_1"],
      ["dataRequests", "dreq_ext"],
      ["incidentLog", "inc_ext"],
    ]) {
      await probe(`ext.${col}.get.${r}`, () => c[r].doc(`${orgP}/${col}/${id}`).get());
      await probe(`ext.${col}.list.${r}`, () => c[r].collection(`${orgP}/${col}`).where("schoolId", "==", SCHOOL_1).get());
    }
  }
  await probe("ext.privacyProfile.update_forbid_key.OWNER", () => c.OWNER.doc(`${orgP}/privacyProfile/${SCHOOL_1}`).update({
    extraBad: true, updatedByUid: UID_OWNER, updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.privacyProfile.update.ADMIN", () => c.ADMIN.doc(`${orgP}/privacyProfile/${SCHOOL_1}`).update({
    responseTimePromiseDays: 14, updatedByUid: UID_ADMIN, updatedByName: "Admin", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.retentionSettings.update_forbid_school.OWNER", () => c.OWNER.doc(`${orgP}/retentionSettings/${SCHOOL_1}`).update({
    schoolId: SCHOOL_2, updatedByUid: UID_OWNER, updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.retentionSettings.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/retentionSettings/${SCHOOL_1}`).delete());
  await probe("ext.consentRecords.update.ADMIN", () => c.ADMIN.doc(`${orgP}/consentRecords/stu_1`).update({
    entries: { p1: { status: "WITHDRAWN" } }, updatedByUid: UID_ADMIN, updatedByName: "Admin", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.consentRecords.update_forbid_stu.OWNER", () => c.OWNER.doc(`${orgP}/consentRecords/stu_1`).update({
    studentId: "stu_2", updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.dataRequests.update.ADMIN", () => c.ADMIN.doc(`${orgP}/dataRequests/dreq_ext`).update({
    status: "DONE", handledByUid: UID_ADMIN, handledByName: "Admin", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.dataRequests.update_forbid_enum.OWNER", () => c.OWNER.doc(`${orgP}/dataRequests/dreq_ext`).update({
    status: "INVALID_STATUS", handledByUid: UID_OWNER, updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.dataRequests.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/dataRequests/dreq_ext`).delete());
  await probe("ext.dataRequests.delete.OWNER", () => c.OWNER.doc(`${orgP}/dataRequests/dreq_ext`).delete());
  await probe("ext.incidentLog.update.ADMIN", () => c.ADMIN.doc(`${orgP}/incidentLog/inc_ext`).update({
    status: "CLOSED", updatedByUid: UID_ADMIN, updatedByName: "Admin", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.incidentLog.update_forbid_enum.OWNER", () => c.OWNER.doc(`${orgP}/incidentLog/inc_ext`).update({
    status: "BOGUS", updatedByUid: UID_OWNER, updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.incidentLog.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/incidentLog/inc_ext`).delete());
  await probe("ext.incidentLog.delete.OWNER", () => c.OWNER.doc(`${orgP}/incidentLog/inc_ext`).delete());

  // E. feePolicy, stock*, documentTypes, studentDocuments across extended roles & ops
  for (const r of ["ACADEMIC_MGR", "LIBRARIAN", "FEE_CLERK", "TCHR_S", "PENDING", "CROSS_ORG", "NON_GUARDIAN", "ANON"]) {
    await probe(`ext.feePolicy.get.${r}`, () => c[r].doc(`${orgP}/feePolicy/${SCHOOL_1}`).get());
    await probe(`ext.feePolicy.list.${r}`, () => c[r].collection(`${orgP}/feePolicy`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.stockCategories.get.${r}`, () => c[r].doc(`${orgP}/stockCategories/scat_1`).get());
    await probe(`ext.stockCategories.list.${r}`, () => c[r].collection(`${orgP}/stockCategories`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.stockItems.get.${r}`, () => c[r].doc(`${orgP}/stockItems/sitm_1`).get());
    await probe(`ext.stockItems.list.${r}`, () => c[r].collection(`${orgP}/stockItems`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.stockSuppliers.get.${r}`, () => c[r].doc(`${orgP}/stockSuppliers/ssup_1`).get());
    await probe(`ext.stockSettings.get.${r}`, () => c[r].doc(`${orgP}/stockSettings/${SCHOOL_1}`).get());
    await probe(`ext.stockTransfers.get.${r}`, () => c[r].doc(`${orgP}/stockTransfers/sxfer_1`).get());
    await probe(`ext.stockTransactions.get.${r}`, () => c[r].doc(`${orgP}/stockTransactions/stk_1`).get());
    await probe(`ext.documentTypes.get.${r}`, () => c[r].doc(`${orgP}/documentTypes/dt_1`).get());
    await probe(`ext.documentTypes.list.${r}`, () => c[r].collection(`${orgP}/documentTypes`).where("schoolId", "==", SCHOOL_1).get());
    await probe(`ext.studentDocuments.get.${r}`, () => c[r].doc(`${orgP}/studentDocuments/stu_1`).get());
    await probe(`ext.studentDocuments.list.${r}`, () => c[r].collection(`${orgP}/studentDocuments`).where("schoolId", "==", SCHOOL_1).get());
  }
  await probe("ext.feePolicy.update.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/feePolicy/${SCHOOL_1}`).update({
    policyRevision: 3, updatedByUid: UID_FEE_CLERK, updatedByName: "FC", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.feePolicy.update_forbid_mode.OWNER", () => c.OWNER.doc(`${orgP}/feePolicy/${SCHOOL_1}`).update({
    roundingMode: "SIDEWAYS", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.stockCategories.update.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/stockCategories/scat_1`).update({
    name: "Uniforms Rev", updatedByUid: UID_LIBRARIAN, updatedByName: "Lib", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.stockCategories.delete.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/stockCategories/scat_del`).delete());
  await probe("ext.stockItems.delete.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/stockItems/sitm_del`).delete());
  await probe("ext.stockSuppliers.delete.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/stockSuppliers/ssup_del`).delete());
  await probe("ext.stockTransactions.create_bad_sign.LIBRARIAN", () => c.LIBRARIAN.doc(`${orgP}/stockTransactions/stx_bad_sign`).set(
    makeStkTx(UID_LIBRARIAN, "Lib", "ISSUE", 1)
  ));
  await probe("ext.documentTypes.update_forbid_enum.OWNER", () => c.OWNER.doc(`${orgP}/documentTypes/dt_1`).update({
    applicableTo: "EVERYONE", updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.documentTypes.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/documentTypes/dt_del`).delete()); // PM-9
  await probe("ext.studentDocuments.update_forbid_stu.OWNER", () => c.OWNER.doc(`${orgP}/studentDocuments/stu_1`).update({
    studentId: "stu_other", updatedByUid: UID_OWNER, updatedByName: "Owner", updatedAtMs: 2001, updatedAt: ts,
  }));
  await probe("ext.studentDocuments.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/studentDocuments/stu_1`).delete());
  await probe("ext.studentDocuments.delete.OWNER", () => c.OWNER.doc(`${orgP}/studentDocuments/stu_1`).delete());

  // F. M10 Driver link & bus summaries
  const m10NowExt = Date.now() - 1000;
  const makeBusMaxCaps = (busKey, ov = {}) => ({
    schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
    busKey, busName: "Coach 1", busNumber: "UP32 AB 1234",
    driverUids: [], status: "ACTIVE", updatedAtMs: m10NowExt, publishedAtMs: m10NowExt,
    summaryHash: "0123456789abcdef0123456789abcdef", truncated: false,
    vehicleChecks: { insuranceExpiry: "2027-03-31", fitnessExpiry: "2027-06-30", pucExpiry: "2027-01-15", permitExpiry: "2028-03-31" },
    routes: [
      {
        routeName: "Morning Route", shift: "MORNING",
        stops: Array.from({ length: 40 }, (_, i) => ({
          order: i + 1, stopName: `Stop ${i + 1}`, plannedTime: "07:30",
          students: i === 0 ? Array.from({ length: 60 }, (_, j) => ({
            childKey: `stu_${j + 1}`, childName: `Student ${j + 1}`, className: "5", section: "A", rollNo: j + 1, guardianCount: 1,
          })) : [],
        })),
      },
      { routeName: "Evening Route", shift: "EVENING", stops: [] },
    ],
    ...ov,
  });
  const M10_ROLES = [...EXT_ROLES, "DRIVER_1", "DRIVER_2", "DRIVER_UNLINKED"];
  for (const r of M10_ROLES) {
    await probe(`ext.busSummaries.get_active.${r}`, () => c[r].doc(`${orgP}/busSummaries/bus_ext`).get());
    await probe(`ext.busSummaries.get_inactive.${r}`, () => c[r].doc(`${orgP}/busSummaries/bus_inactive`).get());
    await probe(`ext.driverLinkCodes.get.${r}`, () => c[r].doc(`${orgP}/driverLinkCodes/DRVC2345`).get());
    await probe(`ext.driverLinkCodes.list.${r}`, () => c[r].collection(`${orgP}/driverLinkCodes`).where("schoolId", "==", SCHOOL_1).get());
  }
  await probe("ext.busSummaries.list_school.S1_EDIT", () => c.S1_EDIT.collection(`${orgP}/busSummaries`).where("schoolId", "==", SCHOOL_1).get());
  await probe("ext.busSummaries.list_school.DRIVER_1", () => c.DRIVER_1.collection(`${orgP}/busSummaries`).where("schoolId", "==", SCHOOL_1).get());
  await probe("ext.busSummaries.collectionGroup.DRIVER_1", () => c.DRIVER_1.collectionGroup("busSummaries").where("driverUids", "array-contains", UID_DRIVER_1).where("status", "==", "ACTIVE").get());
  await probe("ext.busSummaries.collectionGroup.DRIVER_UNLINKED", () => c.DRIVER_UNLINKED.collectionGroup("busSummaries").where("driverUids", "array-contains", UID_DRIVER_UNLINKED).where("status", "==", "ACTIVE").get());
  await probe("ext.busSummaries.create_caps_ok.OWNER", () => c.OWNER.doc(`${orgP}/busSummaries/bus_caps_ok`).set(makeBusMaxCaps("bus_caps_ok")));
  await probe("ext.busSummaries.create_caps_ok.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_s1e`).set(makeBusMaxCaps("bus_s1e")));
  await probe("ext.busSummaries.create_forbid.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/busSummaries/bus_fc`).set(makeBusMaxCaps("bus_fc")));
  await probe("ext.busSummaries.create_forbid.TCHR_S", () => c.TCHR_S.doc(`${orgP}/busSummaries/bus_ts`).set(makeBusMaxCaps("bus_ts")));
  await probe("ext.busSummaries.create_forbid.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/busSummaries/bus_sv`).set(makeBusMaxCaps("bus_sv")));
  await probe("ext.busSummaries.create_forbid.S2_EDIT", () => c.S2_EDIT.doc(`${orgP}/busSummaries/bus_s2`).set(makeBusMaxCaps("bus_s2")));
  await probe("ext.busSummaries.create_over_routes.OWNER", () => c.OWNER.doc(`${orgP}/busSummaries/bus_ovr`).set(makeBusMaxCaps("bus_ovr", {
    routes: [
      { routeName: "R1", shift: "MORNING", stops: [] },
      { routeName: "R2", shift: "EVENING", stops: [] },
      { routeName: "R3", shift: "BOTH", stops: [] },
    ],
  })));
  await probe("ext.busSummaries.create_forbid_pii.OWNER", () => c.OWNER.doc(`${orgP}/busSummaries/bus_pii`).set(makeBusMaxCaps("bus_pii", {
    driverPhone: "9876543210",
  })));
  await probe("ext.busSummaries.create_non_empty_drivers.OWNER", () => c.OWNER.doc(`${orgP}/busSummaries/bus_ned`).set(makeBusMaxCaps("bus_ned", {
    driverUids: [UID_DRIVER_1],
  })));
  await probe("ext.busSummaries.update_refresh.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_ext`).set(makeBusMaxCaps("bus_ext", {
    driverUids: [UID_DRIVER_1], busName: "Updated Coach", updatedAtMs: m10NowExt + 1000, publishedAtMs: m10NowExt + 1000,
  })));
  await probe("ext.busSummaries.update_arbitrary.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busSummaries/bus_ext`).update({
    busName: "Hijacked",
  }));
  await probe("ext.busSummaries.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_caps_ok`).delete());
  await probe("ext.busSummaries.delete.OWNER", () => c.OWNER.doc(`${orgP}/busSummaries/bus_caps_ok`).delete());

  // Driver cannot read any school operational / parent collection
  await probe("ext.driverIsolation.students.DRIVER_1", () => c.DRIVER_1.doc(`${s1P}/students/stu_1`).get());
  await probe("ext.driverIsolation.teachers.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/teachers/tchr_1`).get());
  await probe("ext.driverIsolation.feeReceipts.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/feeReceipts/rcpt_1`).get());
  await probe("ext.driverIsolation.childSummaries.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/childSummaries/ch_active`).get());
  await probe("ext.driverIsolation.otherBus.DRIVER_2", () => c.DRIVER_2.doc(`${orgP}/busSummaries/bus_ext`).get());

  // Driver link codes create, redeem batch (valid, expired, revoked, inactive, over-cap), self-unlink, revoke
  await probe("ext.driverLinkCodes.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/driverLinkCodes/DRVN2345`).set({
    code: "DRVN2345", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
    expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_S1_EDIT, createdAtMs: m10NowExt,
  }));
  await probe("ext.driverLinkCodes.create_bad_maxUses.OWNER", () => c.OWNER.doc(`${orgP}/driverLinkCodes/DRVN9999`).set({
    code: "DRVN9999", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
    expiresAtMs: Date.now() + 86400000, usesLeft: 2, maxUses: 2, revoked: false, createdBy: UID_OWNER, createdAtMs: m10NowExt,
  }));
  await probe("ext.driverLinkCodes.create.FEE_CLERK", () => c.FEE_CLERK.doc(`${orgP}/driverLinkCodes/DRVNFC01`).set({
    code: "DRVNFC01", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_ext",
    expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_FEE_CLERK, createdAtMs: m10NowExt,
  }));
  for (const [label, codeId, busId, existingDrivers] of [
    ["expired", "DRVCEXP1", "bus_ext", [UID_DRIVER_1]],
    ["revoked", "DRVCREV1", "bus_ext", [UID_DRIVER_1]],
    ["inactive", "DRVCINAC", "bus_inactive", [UID_DRIVER_1]],
    ["over_cap", "DRVCFULL", "bus_full_cap", [UID_DRIVER_1, UID_DRIVER_2]],
  ]) {
    const b = c.DRIVER_UNLINKED.batch();
    b.update(c.DRIVER_UNLINKED.doc(`${orgP}/busSummaries/${busId}`), {
      driverUids: [...existingDrivers, UID_DRIVER_UNLINKED], lastLinkCode: codeId, updatedAtMs: m10NowExt,
    });
    b.update(c.DRIVER_UNLINKED.doc(`${orgP}/driverLinkCodes/${codeId}`), { usesLeft: 0 });
    await probe(`ext.driverLinkCodes.redeem_${label}.DRIVER_UNLINKED`, () => b.commit());
  }
  {
    const b = c.DRIVER_2.batch();
    b.update(c.DRIVER_2.doc(`${orgP}/busSummaries/bus_ext`), {
      driverUids: [UID_DRIVER_1, UID_DRIVER_2], lastLinkCode: "DRVC2345", updatedAtMs: m10NowExt,
    });
    b.update(c.DRIVER_2.doc(`${orgP}/driverLinkCodes/DRVC2345`), { usesLeft: 0 });
    await probe("ext.driverLinkCodes.redeem_valid.DRIVER_2", () => b.commit());
  }
  await probe("ext.busSummaries.self_unlink.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busSummaries/bus_ext`).update({
    driverUids: [UID_DRIVER_2], updatedAtMs: m10NowExt + 2000,
  }));
  await probe("ext.busSummaries.revoke_driver.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_ext`).update({
    driverUids: [], updatedAtMs: m10NowExt + 3000,
  }));
  await probe("ext.driverLinkCodes.revoke.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/driverLinkCodes/DRVN2345`).update({
    revoked: true, usesLeft: 0,
  }));
  await probe("ext.driverLinkCodes.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/driverLinkCodes/DRVN2345`).delete());
  await probe("ext.driverLinkCodes.delete.OWNER", () => c.OWNER.doc(`${orgP}/driverLinkCodes/DRVN2345`).delete());

  // G. M11 Live bus location, busViewers, stop lat/lng, childSummaries.transport.busKey
  const svTs = firebaseCompat.firestore.FieldValue.serverTimestamp();
  const delF = firebaseCompat.firestore.FieldValue.delete();
  const m11Now = Date.now();
  await probe("ext.m11.childSummaries.busKey_ok.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m11_ok`).set(makeM8AtCaps("ch_m11_ok", {
    transport: { route: "North", stop: "Gate", mode: "BOTH", busKey: "bus_ext" },
  })));
  await probe("ext.m11.childSummaries.busKey_too_long.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m11_long`).set(makeM8AtCaps("ch_m11_long", {
    transport: { route: "North", stop: "Gate", mode: "BOTH", busKey: "b".repeat(65) },
  })));
  await probe("ext.m11.childSummaries.transport_5keys.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_m11_5k`).set(makeM8AtCaps("ch_m11_5k", {
    transport: { route: "North", stop: "Gate", mode: "BOTH", busKey: "bus_ext", driverName: "Raju" },
  })));
  await probe("ext.m11.busSummaries.stop_coords_ok.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m11_coords`).set(makeBusMaxCaps("bus_m11_coords", {
    routes: [{
      routeName: "Morning", shift: "MORNING",
      stops: [{ order: 1, stopName: "Gate", plannedTime: "07:30", lat: 28.6279, lng: 77.3649, students: [] }],
    }],
  })));
  await probe("ext.m11.busSummaries.stop_coords_bad_lat.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m11_badlat`).set(makeBusMaxCaps("bus_m11_badlat", {
    routes: [{
      routeName: "Morning", shift: "MORNING",
      stops: [{ order: 1, stopName: "Gate", plannedTime: "07:30", lat: 95, lng: 77.3649, students: [] }],
    }],
  })));
  await probe("ext.m11.busViewers.create.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busViewers/bus_ext`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_ext", guardianUids: [UID_GUARDIAN], truncated: false, updatedAtMs: m11Now - 500,
  }));
  await probe("ext.m11.busViewers.create_over_cap.OWNER", () => c.OWNER.doc(`${orgP}/busViewers/bus_ext_ov`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_ext_ov", guardianUids: Array.from({ length: 241 }, (_, i) => `g_${i}`), truncated: true, updatedAtMs: m11Now - 500,
  }));
  for (const r of M10_ROLES) {
    await probe(`ext.m11.busViewers.get.${r}`, () => c[r].doc(`${orgP}/busViewers/bus_ext`).get());
    await probe(`ext.m11.busViewers.list.${r}`, () => c[r].collection(`${orgP}/busViewers`).get());
  }
  await probe("ext.m11.busViewers.create.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/busViewers/bus_g_bad`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_g_bad", guardianUids: [UID_GUARDIAN], truncated: false, updatedAtMs: m11Now,
  }));
  await probe("ext.m11.busViewers.create.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busViewers/bus_d_bad`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_d_bad", guardianUids: [UID_GUARDIAN], truncated: false, updatedAtMs: m11Now,
  }));
  // Re-link DRIVER_1 onto bus_ext cleanly via security-disabled helper or use bus_full_cap (which has [UID_DRIVER_1, UID_DRIVER_2])
  await probe("ext.m11.busLive.start_revoked.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_ext`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_ext", driverUid: UID_DRIVER_1, tripId: "TRPREVOKED01", shift: "MORNING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m11Now - 1000, updatedAtMs: m11Now, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.start_ok.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_full_cap", driverUid: UID_DRIVER_1, tripId: "TRP202612131", shift: "MORNING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, speedKmh: 25, headingDeg: 90, nextStopOrder: 1, atStop: false,
    startedAtMs: m11Now - 2000, updatedAtMs: m11Now, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.start_inactive.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_inactive`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_inactive", driverUid: UID_DRIVER_1, tripId: "TRPINACTIVE1", shift: "MORNING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m11Now - 2000, updatedAtMs: m11Now, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.ping_ok.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).update({
    lat: 28.63, lng: 77.37, accuracyM: 8, speedKmh: 30, updatedAtMs: m11Now + 1000, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.ping_tamper_trip.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).update({
    tripId: "TRPTAMPER001", updatedAtMs: m11Now + 2000, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.ping_bad_lat.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).update({
    lat: 91, updatedAtMs: m11Now + 2000, serverTime: svTs,
  }));
  await probe("ext.m11.busViewers.seed_full_cap.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busViewers/bus_full_cap`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_full_cap", guardianUids: [UID_GUARDIAN], truncated: false, updatedAtMs: m11Now,
  }));
  for (const r of M10_ROLES) {
    await probe(`ext.m11.busLive.get.${r}`, () => c[r].doc(`${orgP}/busLive/bus_full_cap`).get());
    await probe(`ext.m11.busLive.list.${r}`, () => c[r].collection(`${orgP}/busLive`).get());
  }
  await probe("ext.m11.busLive.end_keep_lat.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).update({
    status: "ENDED", updatedAtMs: m11Now + 3000, serverTime: svTs,
  }));
  await probe("ext.m11.busLive.end_ok.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).update({
    status: "ENDED", updatedAtMs: m11Now + 3000, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));
  await probe("ext.m11.busLive.delete.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/busLive/bus_full_cap`).delete());
  await probe("ext.m11.busLive.delete.DRIVER_1", () => c.DRIVER_1.doc(`${orgP}/busLive/bus_full_cap`).delete());
  await probe("ext.m11.busLive.delete.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/busLive/bus_full_cap`).delete());
  await probe("ext.m11.busLive.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busLive/bus_full_cap`).delete());
  await probe("ext.m11.auditLog.busLive.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/auditLog/aud_m11_1`).set({
    actorUid: UID_S1_EDIT, actorName: "S1", action: "BUS_LIVE_ENDED", targetType: "busLive", targetId: "bus_full_cap",
    summary: "Ended stuck live bus trip", schoolId: SCHOOL_1, createdAt: ts,
  }));

  // H. M12 Transport boarding marks (childBusStatus), trip history (busTrips) & busSummaries.childKeys
  const m12DayMs = 86_400_000;
  const m12Now = Date.now() - 1000;
  const m12IstIso = (offsetDays = 0) => {
    const d = new Date(Date.now() + 330 * 60_000 + offsetDays * m12DayMs);
    return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}-${String(d.getUTCDate()).padStart(2, "0")}`;
  };
  const m12Today = m12IstIso(0);
  const m12Yesterday = m12IstIso(-1);
  const m12OldDate = m12IstIso(-3);
  const m12Compact = (iso) => iso.replace(/-/g, "");
  const makeM12Boarding = (childKey, busKey, driverUid, ov = {}) => {
    const date = ov.date || m12Today;
    return {
      schemaVersion: 1, orgId: ORG_ID, childKey, busKey, date, shift: "MORNING",
      tripId: "TRPM12000001", driverUid, status: "BOARDED",
      boardedAtMs: m12Now - 500, boardedStopOrder: 1,
      updatedAtMs: m12Now, serverTime: svTs, expireAtMs: m12Now + 8 * m12DayMs,
      ...ov,
    };
  };
  const makeM12Trip = (busKey, tripId, driverUid, ov = {}) => ({
    schemaVersion: 1, orgId: ORG_ID, busKey, tripId, driverUid, shift: "MORNING", date: m12Today,
    startedAtMs: m12Now - 1_800_000, endedAtMs: m12Now, endedBy: "DRIVER",
    distanceKm: 11.5, pingsSent: 120,
    stopsReached: [{ order: 1, arrivedAtMs: m12Now - 1_500_000, departedAtMs: m12Now - 1_440_000 }],
    boardedCount: 15, droppedCount: 15, absentCount: 1,
    expireAtMs: m12Now + 8 * m12DayMs, serverTime: svTs,
    ...ov,
  });

  // H.1 busSummaries.childKeys additive validation
  await probe("ext.m12.busSummaries.childKeys_ok.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m12_ck`).set(
    makeBusMaxCaps("bus_m12_ck", { childKeys: ["ch_active", "stu_2"], childKeysTruncated: false })
  ));
  // D7a-1: busSummaries.childKeys cap raised 60 -> 120 (flips DENY -> ALLOW)
  await probe("ext.m12.busSummaries.childKeys_over60.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m12_ck61`).set(
    makeBusMaxCaps("bus_m12_ck61", { childKeys: Array.from({ length: 61 }, (_, i) => `stu_${i}`), childKeysTruncated: true })
  ));
  await probe("ext.m12.busSummaries.childKeys_badBool.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m12_ckb`).set(
    makeBusMaxCaps("bus_m12_ckb", { childKeys: ["ch_active"], childKeysTruncated: "yes" })
  ));
  // Fail-closed create BEFORE bus_full_cap has childKeys
  await probe("ext.m12.childBusStatus.create_missing_childKeys.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/ch_active_${m12Compact(m12Today)}`).set(
      makeM12Boarding("ch_active", "bus_full_cap", UID_DRIVER_1)
    )
  );
  // Populate childKeys on bus_full_cap (retaining [UID_DRIVER_1, UID_DRIVER_2])
  await probe("ext.m12.busSummaries.add_childKeys_full_cap.S1_EDIT", () =>
    c.S1_EDIT.doc(`${orgP}/busSummaries/bus_full_cap`).set(
      makeBusMaxCaps("bus_full_cap", {
        driverUids: [UID_DRIVER_1, UID_DRIVER_2],
        childKeys: ["ch_active", "stu_2"],
        childKeysTruncated: false,
      })
    )
  );

  // H.2 childBusStatus CREATE & UPDATE
  const m12CbsId = `ch_active_${m12Compact(m12Today)}`;
  const m12CbsYestId = `ch_active_${m12Compact(m12Yesterday)}`;
  const m12CbsWaitId = `ch_active_${m12Compact(m12IstIso(1))}`;
  await probe("ext.m12.childBusStatus.get_missing_waiting.GUARDIAN", () =>
    c.GUARDIAN.doc(`${orgP}/childBusStatus/${m12CbsWaitId}`).get()
  );
  await probe("ext.m12.childBusStatus.get_missing_other.NON_GUARDIAN", () =>
    c.NON_GUARDIAN.doc(`${orgP}/childBusStatus/${m12CbsWaitId}`).get()
  );
  await probe("ext.m12.childBusStatus.create_ok_today.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).set(
      makeM12Boarding("ch_active", "bus_full_cap", UID_DRIVER_1)
    )
  );
  await probe("ext.m12.childBusStatus.create_ok_yesterday.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsYestId}`).set(
      makeM12Boarding("ch_active", "bus_full_cap", UID_DRIVER_1, { date: m12Yesterday, status: "ABSENT" })
    )
  );
  await probe("ext.m12.childBusStatus.create_old_date.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/ch_active_${m12Compact(m12OldDate)}`).set(
      makeM12Boarding("ch_active", "bus_full_cap", UID_DRIVER_1, { date: m12OldDate })
    )
  );
  await probe("ext.m12.childBusStatus.create_direct_dropped.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { status: "DROPPED" })
    )
  );
  await probe("ext.m12.childBusStatus.create_unlisted_child.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_other_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_other", "bus_full_cap", UID_DRIVER_1)
    )
  );
  await probe("ext.m12.childBusStatus.create_inactive_bus.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_inactive", UID_DRIVER_1)
    )
  );
  await probe("ext.m12.childBusStatus.create_unlinked.DRIVER_UNLINKED", () =>
    c.DRIVER_UNLINKED.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_UNLINKED)
    )
  );
  await probe("ext.m12.childBusStatus.create_spoof_uid.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_2)
    )
  );
  await probe("ext.m12.childBusStatus.create_docId_mismatch.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Yesterday)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { date: m12Today })
    )
  );
  await probe("ext.m12.childBusStatus.create_extra_key.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { childName: "Aarav" })
    )
  );
  await probe("ext.m12.childBusStatus.create_bad_expire.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { expireAtMs: m12Now + 12 * m12DayMs })
    )
  );
  await probe("ext.m12.childBusStatus.create_bad_serverTime.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { serverTime: ts })
    )
  );
  await probe("ext.m12.childBusStatus.create_bad_shift.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_DRIVER_1, { shift: "BOTH" })
    )
  );
  await probe("ext.m12.childBusStatus.create_staff.OWNER", () =>
    c.OWNER.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_OWNER)
    )
  );
  await probe("ext.m12.childBusStatus.create_guardian.GUARDIAN", () =>
    c.GUARDIAN.doc(`${orgP}/childBusStatus/stu_2_${m12Compact(m12Today)}`).set(
      makeM12Boarding("stu_2", "bus_full_cap", UID_GUARDIAN)
    )
  );

  // Status transitions & immutability
  await probe("ext.m12.childBusStatus.update_to_dropped.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "DROPPED", droppedAtMs: m12Now + 200, droppedStopOrder: 4, updatedAtMs: m12Now + 200, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_dropped_to_absent.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "ABSENT", updatedAtMs: m12Now + 300, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_dropped_to_notboarded.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "NOT_BOARDED", updatedAtMs: m12Now + 310, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_dropped_to_boarded.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "BOARDED", updatedAtMs: m12Now + 400, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_boarded_to_notboarded.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "NOT_BOARDED", updatedAtMs: m12Now + 500, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_notboarded_to_dropped.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "DROPPED", droppedAtMs: m12Now + 550, updatedAtMs: m12Now + 550, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_notboarded_to_boarded.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "BOARDED", boardedAtMs: m12Now + 600, updatedAtMs: m12Now + 600, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_tamper_tripId.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      tripId: "TRPTAMPER999", updatedAtMs: m12Now + 700, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_tamper_driverUid.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      driverUid: UID_DRIVER_2, updatedAtMs: m12Now + 710, serverTime: svTs,
    })
  );
  await probe("ext.m12.childBusStatus.update_other_driver.DRIVER_2", () =>
    c.DRIVER_2.doc(`${orgP}/childBusStatus/${m12CbsId}`).update({
      status: "DROPPED", updatedAtMs: m12Now + 720, serverTime: svTs,
    })
  );

  // H.3 childBusStatus READ & DELETE matrix
  for (const r of M10_ROLES) {
    await probe(`ext.m12.childBusStatus.get.${r}`, () =>
      c[r].doc(`${orgP}/childBusStatus/${m12CbsId}`).get()
    );
    await probe(`ext.m12.childBusStatus.list_bus.${r}`, () =>
      c[r].collection(`${orgP}/childBusStatus`).where("busKey", "==", "bus_full_cap").get()
    );
    await probe(`ext.m12.childBusStatus.list_child.${r}`, () =>
      c[r].collection(`${orgP}/childBusStatus`).where("childKey", "==", "ch_active").get()
    );
  }
  await probe("ext.m12.childBusStatus.list_unfiltered.DRIVER_1", () =>
    c.DRIVER_1.collection(`${orgP}/childBusStatus`).get()
  );
  for (const r of ["OWNER", "S1_EDIT", "DRIVER_1", "GUARDIAN", "OUTSIDER", "ANON"]) {
    await probe(`ext.m12.childBusStatus.delete.${r}`, () =>
      c[r].doc(`${orgP}/childBusStatus/${m12CbsId}`).delete()
    );
  }

  // H.4 busTrips CREATE, idempotent UPDATE, READ & DELETE matrix
  const m12TripId = "TRPM12000001";
  const m12TripDocId = `bus_full_cap_${m12TripId}`;
  const m12ValidTrip = makeM12Trip("bus_full_cap", m12TripId, UID_DRIVER_1);
  await probe("ext.m12.busTrips.create_ok.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/${m12TripDocId}`).set(m12ValidTrip)
  );
  await probe("ext.m12.busTrips.update_idempotent.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/${m12TripDocId}`).set({ ...m12ValidTrip, serverTime: svTs })
  );
  await probe("ext.m12.busTrips.update_change_distance.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/${m12TripDocId}`).update({ distanceKm: 15.0, serverTime: svTs })
  );
  await probe("ext.m12.busTrips.update_other_driver.DRIVER_2", () =>
    c.DRIVER_2.doc(`${orgP}/busTrips/${m12TripDocId}`).update({ serverTime: svTs })
  );
  await probe("ext.m12.busTrips.create_top_coords.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD001`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD001", UID_DRIVER_1, { lat: 28.6, lng: 77.3 })
    )
  );
  await probe("ext.m12.busTrips.create_stop_coords.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD002`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD002", UID_DRIVER_1, {
        stopsReached: [{ order: 1, arrivedAtMs: m12Now - 1000, lat: 28.6, lng: 77.3 }],
      })
    )
  );
  await probe("ext.m12.busTrips.create_docId_mismatch.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_WRONGID00001`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD003", UID_DRIVER_1)
    )
  );
  await probe("ext.m12.busTrips.create_ended_before_start.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD004`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD004", UID_DRIVER_1, { startedAtMs: m12Now, endedAtMs: m12Now - 500 })
    )
  );
  await probe("ext.m12.busTrips.create_distance_over500.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD005`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD005", UID_DRIVER_1, { distanceKm: 501 })
    )
  );
  await probe("ext.m12.busTrips.create_pings_over5000.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD006`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD006", UID_DRIVER_1, { pingsSent: 5001 })
    )
  );
  await probe("ext.m12.busTrips.create_boarded_over60.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD007`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD007", UID_DRIVER_1, { boardedCount: 61 })
    )
  );
  await probe("ext.m12.busTrips.create_bad_endedBy.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD008`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD008", UID_DRIVER_1, { endedBy: "CRON" })
    )
  );
  await probe("ext.m12.busTrips.create_inactive_bus.DRIVER_1", () =>
    c.DRIVER_1.doc(`${orgP}/busTrips/bus_inactive_TRPM12BAD009`).set(
      makeM12Trip("bus_inactive", "TRPM12BAD009", UID_DRIVER_1)
    )
  );
  await probe("ext.m12.busTrips.create_unlinked.DRIVER_UNLINKED", () =>
    c.DRIVER_UNLINKED.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD010`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD010", UID_DRIVER_UNLINKED)
    )
  );
  await probe("ext.m12.busTrips.create_guardian.GUARDIAN", () =>
    c.GUARDIAN.doc(`${orgP}/busTrips/bus_full_cap_TRPM12BAD011`).set(
      makeM12Trip("bus_full_cap", "TRPM12BAD011", UID_GUARDIAN)
    )
  );

  for (const r of M10_ROLES) {
    await probe(`ext.m12.busTrips.get.${r}`, () =>
      c[r].doc(`${orgP}/busTrips/${m12TripDocId}`).get()
    );
    await probe(`ext.m12.busTrips.list_bus.${r}`, () =>
      c[r].collection(`${orgP}/busTrips`).where("busKey", "==", "bus_full_cap").get()
    );
  }
  await probe("ext.m12.busTrips.list_unfiltered.DRIVER_1", () =>
    c.DRIVER_1.collection(`${orgP}/busTrips`).get()
  );
  for (const r of ["OWNER", "S1_EDIT", "DRIVER_1", "GUARDIAN", "ANON"]) {
    await probe(`ext.m12.busTrips.delete.${r}`, () =>
      c[r].doc(`${orgP}/busTrips/${m12TripDocId}`).delete()
    );
  }

  // I. M13 DRIVER & HELPER roles, strict membership gate, self-unlink, expireAt TTL, and 44 school isolation probes
  const UID_M13_DRV = "uid_m13_drv";
  const UID_M13_HLP = "uid_m13_hlp";
  const UID_M13_DRV_REM = "uid_m13_drv_rem";
  const UID_M13_DRV_MISS = "uid_m13_drv_miss";
  const UID_M13_OTHER = "uid_m13_other";
  const UID_M13_DRV_UNL = "uid_m13_drv_unl";
  const m13c = {
    DRV: testEnv.authenticatedContext(UID_M13_DRV, { email: "m13drv@diff.test", email_verified: true }).firestore(),
    HLP: testEnv.authenticatedContext(UID_M13_HLP, { email: "m13hlp@diff.test", email_verified: true }).firestore(),
    REM: testEnv.authenticatedContext(UID_M13_DRV_REM, { email: "m13rem@diff.test", email_verified: true }).firestore(),
    MISS: testEnv.authenticatedContext(UID_M13_DRV_MISS, { email: "m13miss@diff.test", email_verified: true }).firestore(),
    OTHER: testEnv.authenticatedContext(UID_M13_OTHER, { email: "m13oth@diff.test", email_verified: true }).firestore(),
    UNL: testEnv.authenticatedContext(UID_M13_DRV_UNL, { email: "m13unl@diff.test", email_verified: true }).firestore(),
  };
  const m13Now = Date.now() - 1000;
  const m13ExpMs = m13Now + 8 * m12DayMs;
  const m13ExpTs = Timestamp.fromMillis(m13ExpMs);
  const m13TodayCompact = m12Compact(m12Today);
  const m13YestCompact = m12Compact(m12Yesterday);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adb = ctx.firestore();
    await adb.doc(`${orgP}/members/${UID_M13_DRV}`).set(memberDoc(UID_M13_DRV, "DRIVER", perms("none"), { schools: [] }));
    await adb.doc(`${orgP}/members/${UID_M13_HLP}`).set(memberDoc(UID_M13_HLP, "HELPER", perms("none"), { schools: [] }));
    await adb.doc(`${orgP}/members/${UID_M13_DRV_REM}`).set(memberDoc(UID_M13_DRV_REM, "DRIVER", perms("none"), { schools: [], status: "removed" }));
    await adb.doc(`${orgP}/members/${UID_M13_OTHER}`).set(memberDoc(UID_M13_OTHER, "OTHER", perms("none"), { schools: [SCHOOL_1] }));
    await adb.doc(`${orgP}/members/${UID_M13_DRV_UNL}`).set(memberDoc(UID_M13_DRV_UNL, "DRIVER", perms("none"), { schools: [] }));
    // No member doc for UID_M13_DRV_MISS

    await adb.doc(`${orgP}/busSummaries/bus_m13_ok`).set(makeBusMaxCaps("bus_m13_ok", {
      driverUids: [UID_M13_DRV, UID_M13_HLP], childKeys: ["ch_active", "stu_2"], childKeysTruncated: false,
    }));
    await adb.doc(`${orgP}/busSummaries/bus_m13_inact`).set(makeBusMaxCaps("bus_m13_inact", {
      driverUids: [UID_M13_DRV], status: "INACTIVE", childKeys: ["ch_active"], childKeysTruncated: false,
    }));
    await adb.doc(`${orgP}/busSummaries/bus_m13_gate`).set(makeBusMaxCaps("bus_m13_gate", {
      driverUids: [UID_M13_DRV_REM, UID_M13_DRV_MISS], childKeys: ["ch_active", "stu_2"], childKeysTruncated: false,
    }));
    await adb.doc(`${orgP}/busSummaries/bus_m13_other`).set(makeBusMaxCaps("bus_m13_other", {
      driverUids: [UID_M13_OTHER], childKeys: ["ch_active", "stu_2"], childKeysTruncated: false,
    }));
    await adb.doc(`${orgP}/busSummaries/bus_m13_empty`).set(makeBusMaxCaps("bus_m13_empty", {
      driverUids: [], childKeys: ["ch_active"], childKeysTruncated: false,
    }));
    await adb.doc(`${orgP}/driverLinkCodes/M13CODE1`).set({
      code: "M13CODE1", orgId: ORG_ID, schoolId: SCHOOL_1, busKey: "bus_m13_empty",
      expiresAtMs: Date.now() + 86400000, usesLeft: 1, maxUses: 1, revoked: false, createdBy: UID_OWNER, createdAtMs: m13Now,
    });
    await adb.doc(`${orgP}/busLive/bus_m13_inact`).set({
      schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_inact", driverUid: UID_M13_DRV,
      tripId: "TRPM13INACT1", shift: "MORNING", status: "RUNNING",
      lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m13Now - 2000, updatedAtMs: m13Now, serverTime: ts,
    });
    await adb.doc(`${orgP}/busLive/bus_m13_gate`).set({
      schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_gate", driverUid: UID_M13_DRV_REM,
      tripId: "TRPM13GATE01", shift: "MORNING", status: "RUNNING",
      lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m13Now - 2000, updatedAtMs: m13Now, serverTime: ts,
    });
    await adb.doc(`${orgP}/childBusStatus/stu_2_${m13TodayCompact}`).set(
      makeM12Boarding("stu_2", "bus_m13_gate", UID_M13_DRV_REM, { serverTime: ts })
    );
    await adb.doc(`${orgP}/busTrips/bus_m13_gate_TRPM13GATE01`).set(
      makeM12Trip("bus_m13_gate", "TRPM13GATE01", UID_M13_DRV_REM, { serverTime: ts })
    );
  });

  // I.1 Role allow-list (10 probes)
  const UID_M13_JOINER = "uid_m13_joiner";
  const m13JoinerDb = testEnv.authenticatedContext(UID_M13_JOINER, { email: "m13join@diff.test", email_verified: true }).firestore();
  await probe("ext.m13.roles.member_driver.OWNER", () => c.OWNER.doc(`${orgP}/members/m13_new_drv`).set(memberDoc("m13_new_drv", "DRIVER", perms("none"), { schools: [] })));
  await probe("ext.m13.roles.member_helper.OWNER", () => c.OWNER.doc(`${orgP}/members/m13_new_hlp`).set(memberDoc("m13_new_hlp", "HELPER", perms("none"), { schools: [] })));
  await probe("ext.m13.roles.member_bad.OWNER", () => c.OWNER.doc(`${orgP}/members/m13_new_bad`).set(memberDoc("m13_new_bad", "SUPER_DRIVER", perms("none"), { schools: [] })));
  await probe("ext.m13.roles.self_promote.M13_DRV", () => m13c.DRV.doc(`${orgP}/members/${UID_M13_DRV}`).update({ role: "OWNER" }));
  await probe("ext.m13.roles.joinReq_driver.M13_JOINER", () => m13JoinerDb.doc(`${orgP}/joinRequests/${UID_M13_JOINER}`).set({
    uid: UID_M13_JOINER, name: "Driver", email: "m13join@diff.test", phone: "9000000001",
    requestedRole: "DRIVER", message: "Route 1", status: "pending", createdAt: ts, updatedAt: ts,
  }));
  await probe("ext.m13.roles.joinReq_helper.M13_JOINER", () => m13JoinerDb.doc(`${orgP}/joinRequests/${UID_M13_JOINER}`).set({
    uid: UID_M13_JOINER, name: "Helper", email: "m13join@diff.test", phone: "9000000002",
    requestedRole: "HELPER", message: "Route 1", status: "pending", createdAt: ts, updatedAt: ts,
  }));
  await probe("ext.m13.roles.joinReq_owner_forbid.M13_JOINER", () => m13JoinerDb.doc(`${orgP}/joinRequests/${UID_M13_JOINER}`).set({
    uid: UID_M13_JOINER, name: "Bad", email: "m13join@diff.test", phone: "9000000003",
    requestedRole: "OWNER", message: "No", status: "pending", createdAt: ts, updatedAt: ts,
  }));
  await probe("ext.m13.roles.invite_driver.OWNER", () => c.OWNER.doc(`${orgP}/inviteCodes/M13DRVIN`).set({
    code: "M13DRVIN", orgId: ORG_ID, orgName: "Diff Org", presetRole: "DRIVER", allSchools: false, schools: [],
    permissions: perms("none"), expiresAt: futureTs(), usedByUid: "", createdByUid: UID_OWNER, createdAt: ts,
  }));
  await probe("ext.m13.roles.invite_helper.OWNER", () => c.OWNER.doc(`${orgP}/inviteCodes/M13HLPIN`).set({
    code: "M13HLPIN", orgId: ORG_ID, orgName: "Diff Org", presetRole: "HELPER", allSchools: false, schools: [],
    permissions: perms("none"), expiresAt: futureTs(), usedByUid: "", createdByUid: UID_OWNER, createdAt: ts,
  }));
  await probe("ext.m13.roles.invite_bad.OWNER", () => c.OWNER.doc(`${orgP}/inviteCodes/M13BADIN`).set({
    code: "M13BADIN", orgId: ORG_ID, orgName: "Diff Org", presetRole: "CONDUCTOR", allSchools: false, schools: [],
    permissions: perms("none"), expiresAt: futureTs(), usedByUid: "", createdByUid: UID_OWNER, createdAt: ts,
  }));

  // I.2 Strict gate on busSummaries + collectionGroup + redeem batch (22 probes)
  for (const [tag, db, uid, busId] of [
    ["DRV", m13c.DRV, UID_M13_DRV, "bus_m13_ok"],
    ["HLP", m13c.HLP, UID_M13_HLP, "bus_m13_ok"],
    ["UNL", m13c.UNL, UID_M13_DRV_UNL, "bus_m13_ok"],
    ["REM", m13c.REM, UID_M13_DRV_REM, "bus_m13_gate"],
    ["MISS", m13c.MISS, UID_M13_DRV_MISS, "bus_m13_gate"],
    ["OTHER", m13c.OTHER, UID_M13_OTHER, "bus_m13_other"],
  ]) {
    await probe(`ext.m13.busSummaries.get.${tag}`, () => db.doc(`${orgP}/busSummaries/${busId}`).get());
    await probe(`ext.m13.busSummaries.orgList.${tag}`, () => db.collection(`${orgP}/busSummaries`).where("driverUids", "array-contains", uid).where("status", "==", "ACTIVE").get());
    await probe(`ext.m13.busSummaries.cgScoped.${tag}`, () => db.collectionGroup("busSummaries").where("orgId", "==", ORG_ID).where("driverUids", "array-contains", uid).where("status", "==", "ACTIVE").get());
  }
  await probe("ext.m13.busSummaries.cgUnscoped.DRV", () => m13c.DRV.collectionGroup("busSummaries").where("driverUids", "array-contains", UID_M13_DRV).where("status", "==", "ACTIVE").get());
  for (const [tag, db, uid] of [
    ["REM", m13c.REM, UID_M13_DRV_REM],
    ["MISS", m13c.MISS, UID_M13_DRV_MISS],
    ["OTHER", m13c.OTHER, UID_M13_OTHER],
    ["UNL", m13c.UNL, UID_M13_DRV_UNL],
  ]) {
    const rb = db.batch();
    rb.update(db.doc(`${orgP}/driverLinkCodes/M13CODE1`), { usesLeft: 0 });
    rb.update(db.doc(`${orgP}/busSummaries/bus_m13_empty`), { driverUids: [uid], lastLinkCode: "M13CODE1", updatedAtMs: m13Now });
    await probe(`ext.m13.driverLinkCodes.redeem.${tag}`, () => rb.commit());
  }

  // I.3 Strict gate on busLive (17 probes)
  await probe("ext.m13.busLive.start.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_ok", driverUid: UID_M13_DRV, tripId: "TRPM13LIVE01", shift: "MORNING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m13Now - 2000, updatedAtMs: m13Now, serverTime: svTs,
  }));
  await probe("ext.m13.busLive.ping.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    lat: 28.63, lng: 77.37, updatedAtMs: m13Now + 100, serverTime: svTs,
  }));
  await probe("ext.m13.busLive.get.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).get());
  await probe("ext.m13.busLive.get.HLP", () => m13c.HLP.doc(`${orgP}/busLive/bus_m13_ok`).get());
  await probe("ext.m13.busLive.get.UNL", () => m13c.UNL.doc(`${orgP}/busLive/bus_m13_ok`).get());
  await probe("ext.m13.busLive.get.REM", () => m13c.REM.doc(`${orgP}/busLive/bus_m13_gate`).get());
  await probe("ext.m13.busLive.get.MISS", () => m13c.MISS.doc(`${orgP}/busLive/bus_m13_gate`).get());
  await probe("ext.m13.busLive.get.OTHER", () => m13c.OTHER.doc(`${orgP}/busLive/bus_m13_other`).get());
  await probe("ext.m13.busLive.ping_gate.REM", () => m13c.REM.doc(`${orgP}/busLive/bus_m13_gate`).update({
    lat: 28.64, lng: 77.38, updatedAtMs: m13Now + 200, serverTime: svTs,
  }));
  await probe("ext.m13.busLive.end_gate.REM", () => m13c.REM.doc(`${orgP}/busLive/bus_m13_gate`).update({
    status: "ENDED", updatedAtMs: m13Now + 300, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));
  await probe("ext.m13.busLive.start_other.OTHER", () => m13c.OTHER.doc(`${orgP}/busLive/bus_m13_other`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_other", driverUid: UID_M13_OTHER, tripId: "TRPM13OTHR01", shift: "MORNING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m13Now - 2000, updatedAtMs: m13Now, serverTime: svTs,
  }));
  await probe("ext.m13.busLive.ping_inactive.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_inact`).update({
    lat: 28.64, lng: 77.38, updatedAtMs: m13Now + 200, serverTime: svTs,
  }));
  await probe("ext.m13.busLive.end_inactive.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_inact`).update({
    status: "ENDED", updatedAtMs: m13Now + 300, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));
  await probe("ext.m13.busLive.end_ok.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    status: "ENDED", updatedAtMs: m13Now + 400, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));
  await probe("ext.m13.busLive.start_helper.HLP", () => m13c.HLP.doc(`${orgP}/busLive/bus_m13_ok`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_ok", driverUid: UID_M13_HLP, tripId: "TRPM13HLPL01", shift: "EVENING",
    status: "RUNNING", lat: 28.6279, lng: 77.3649, accuracyM: 10, startedAtMs: m13Now - 1000, updatedAtMs: m13Now + 500, serverTime: svTs,
  }));

  // I.4 Strict gate + expireAt TTL on childBusStatus (24 probes)
  const m13CbsOk = `ch_active_${m13TodayCompact}`;
  const m13CbsYest = `ch_active_${m13YestCompact}`;
  await probe("ext.m13.childBusStatus.create_with_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${m13CbsOk}`).set(
    makeM12Boarding("ch_active", "bus_m13_ok", UID_M13_DRV, { expireAtMs: m13ExpMs, expireAt: m13ExpTs })
  ));
  await probe("ext.m13.childBusStatus.create_without_expireAt.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/${m13CbsYest}`).set(
    makeM12Boarding("ch_active", "bus_m13_ok", UID_M13_HLP, { date: m12Yesterday, expireAtMs: m13ExpMs })
  ));
  await probe("ext.m13.childBusStatus.create_expireAt_mismatch.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/stu_2_${m13YestCompact}`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_DRV, { date: m12Yesterday, expireAtMs: m13ExpMs, expireAt: Timestamp.fromMillis(m13ExpMs + 60000) })
  ));
  await probe("ext.m13.childBusStatus.create_expireAt_int.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/stu_2_${m13YestCompact}`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_DRV, { date: m12Yesterday, expireAtMs: m13ExpMs, expireAt: m13ExpMs })
  ));
  await probe("ext.m13.childBusStatus.create_expireAt_str.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/stu_2_${m13YestCompact}`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_DRV, { date: m12Yesterday, expireAtMs: m13ExpMs, expireAt: "2026-12-21T00:00:00Z" })
  ));
  await probe("ext.m13.childBusStatus.update_keep_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${m13CbsOk}`).update({
    status: "DROPPED", droppedAtMs: m13Now + 500, droppedStopOrder: 2, updatedAtMs: m13Now + 500, serverTime: svTs,
  }));
  await probe("ext.m13.childBusStatus.update_mutate_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${m13CbsOk}`).update({
    expireAt: Timestamp.fromMillis(m13ExpMs + 1000), updatedAtMs: m13Now + 600, serverTime: svTs,
  }));
  await probe("ext.m13.childBusStatus.update_delete_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${m13CbsOk}`).update({
    expireAt: delF, updatedAtMs: m13Now + 700, serverTime: svTs,
  }));
  await probe("ext.m13.childBusStatus.update_add_expireAt.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/${m13CbsYest}`).update({
    expireAt: m13ExpTs, updatedAtMs: m13Now + 800, serverTime: svTs,
  }));
  for (const [tag, db, docId, busId] of [
    ["DRV", m13c.DRV, m13CbsOk, "bus_m13_ok"],
    ["HLP", m13c.HLP, m13CbsOk, "bus_m13_ok"],
    ["UNL", m13c.UNL, m13CbsOk, "bus_m13_ok"],
    ["REM", m13c.REM, `stu_2_${m13TodayCompact}`, "bus_m13_gate"],
    ["MISS", m13c.MISS, `stu_2_${m13TodayCompact}`, "bus_m13_gate"],
    ["OTHER", m13c.OTHER, `stu_2_${m13TodayCompact}`, "bus_m13_other"],
  ]) {
    await probe(`ext.m13.childBusStatus.get.${tag}`, () => db.doc(`${orgP}/childBusStatus/${docId}`).get());
    await probe(`ext.m13.childBusStatus.list.${tag}`, () => db.collection(`${orgP}/childBusStatus`).where("busKey", "==", busId).get());
  }
  await probe("ext.m13.childBusStatus.create_gate.REM", () => m13c.REM.doc(`${orgP}/childBusStatus/stu_2_${m13YestCompact}`).set(
    makeM12Boarding("stu_2", "bus_m13_gate", UID_M13_DRV_REM, { date: m12Yesterday })
  ));
  await probe("ext.m13.childBusStatus.create_gate.OTHER", () => m13c.OTHER.doc(`${orgP}/childBusStatus/stu_2_${m13YestCompact}`).set(
    makeM12Boarding("stu_2", "bus_m13_other", UID_M13_OTHER, { date: m12Yesterday })
  ));
  await probe("ext.m13.childBusStatus.update_gate.REM", () => m13c.REM.doc(`${orgP}/childBusStatus/stu_2_${m13TodayCompact}`).update({
    status: "DROPPED", droppedAtMs: m13Now + 900, updatedAtMs: m13Now + 900, serverTime: svTs,
  }));

  // I.5 Strict gate + expireAt TTL on busTrips (21 probes)
  const m13TripWithExp = makeM12Trip("bus_m13_ok", "TRPM13EXP001", UID_M13_DRV, { expireAtMs: m13ExpMs, expireAt: m13ExpTs });
  const m13TripNoExp = makeM12Trip("bus_m13_ok", "TRPM13EXP002", UID_M13_HLP, { expireAtMs: m13ExpMs });
  await probe("ext.m13.busTrips.create_with_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP001`).set(m13TripWithExp));
  await probe("ext.m13.busTrips.create_without_expireAt.HLP", () => m13c.HLP.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP002`).set(m13TripNoExp));
  await probe("ext.m13.busTrips.update_idempotent_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP001`).set({ ...m13TripWithExp, serverTime: svTs }));
  await probe("ext.m13.busTrips.create_expireAt_mismatch.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP003`).set(
    makeM12Trip("bus_m13_ok", "TRPM13EXP003", UID_M13_DRV, { expireAtMs: m13ExpMs, expireAt: Timestamp.fromMillis(m13ExpMs + 60000) })
  ));
  await probe("ext.m13.busTrips.create_expireAt_int.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP004`).set(
    makeM12Trip("bus_m13_ok", "TRPM13EXP004", UID_M13_DRV, { expireAtMs: m13ExpMs, expireAt: m13ExpMs })
  ));
  await probe("ext.m13.busTrips.update_mutate_expireAt.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP001`).update({
    expireAt: Timestamp.fromMillis(m13ExpMs + 1000), serverTime: svTs,
  }));
  await probe("ext.m13.busTrips.update_add_expireAt.HLP", () => m13c.HLP.doc(`${orgP}/busTrips/bus_m13_ok_TRPM13EXP002`).update({
    expireAt: m13ExpTs, serverTime: svTs,
  }));
  for (const [tag, db, docId, busId] of [
    ["DRV", m13c.DRV, "bus_m13_ok_TRPM13EXP001", "bus_m13_ok"],
    ["HLP", m13c.HLP, "bus_m13_ok_TRPM13EXP001", "bus_m13_ok"],
    ["UNL", m13c.UNL, "bus_m13_ok_TRPM13EXP001", "bus_m13_ok"],
    ["REM", m13c.REM, "bus_m13_gate_TRPM13GATE01", "bus_m13_gate"],
    ["MISS", m13c.MISS, "bus_m13_gate_TRPM13GATE01", "bus_m13_gate"],
    ["OTHER", m13c.OTHER, "bus_m13_gate_TRPM13GATE01", "bus_m13_other"],
  ]) {
    await probe(`ext.m13.busTrips.get.${tag}`, () => db.doc(`${orgP}/busTrips/${docId}`).get());
    await probe(`ext.m13.busTrips.list.${tag}`, () => db.collection(`${orgP}/busTrips`).where("busKey", "==", busId).get());
  }
  await probe("ext.m13.busTrips.create_gate.REM", () => m13c.REM.doc(`${orgP}/busTrips/bus_m13_gate_TRPM13REM001`).set(
    makeM12Trip("bus_m13_gate", "TRPM13REM001", UID_M13_DRV_REM)
  ));
  await probe("ext.m13.busTrips.create_gate.OTHER", () => m13c.OTHER.doc(`${orgP}/busTrips/bus_m13_other_TRPM13OTH001`).set(
    makeM12Trip("bus_m13_other", "TRPM13OTH001", UID_M13_OTHER)
  ));

  // I.6 Self-unlink MUST remain allowed even when removed / missing member / OTHER role (3 probes)
  await probe("ext.m13.busSummaries.self_unlink.REM", () => m13c.REM.doc(`${orgP}/busSummaries/bus_m13_gate`).update({
    driverUids: [UID_M13_DRV_MISS], updatedAtMs: m13Now + 2000,
  }));
  await probe("ext.m13.busSummaries.self_unlink.MISS", () => m13c.MISS.doc(`${orgP}/busSummaries/bus_m13_gate`).update({
    driverUids: [], updatedAtMs: m13Now + 3000,
  }));
  await probe("ext.m13.busSummaries.self_unlink.OTHER", () => m13c.OTHER.doc(`${orgP}/busSummaries/bus_m13_other`).update({
    driverUids: [], updatedAtMs: m13Now + 4000,
  }));

  // I.7 44 school-data isolation probes for active DRIVER and active HELPER
  for (const [tag, db] of [["DRV", m13c.DRV], ["HLP", m13c.HLP]]) {
    const readPaths = [
      ["students", `${s1P}/students/stu_1`],
      ["marks", `${s1P}/marks/m_1`],
      ["attendance", `${s1P}/attendance/att_1`],
      ["classDiary", `${s1P}/classDiary/cd_1`],
      ["teachers", `${orgP}/teachers/tchr_1`],
      ["feeStructures", `${orgP}/feeStructures/fs_1`],
      ["feeReceipts", `${orgP}/feeReceipts/rcpt_1`],
      ["studentDocuments", `${orgP}/studentDocuments/stu_1`],
      ["stockCategories", `${orgP}/stockCategories/scat_1`],
      ["childSummaries", `${orgP}/childSummaries/ch_active`],
      ["busViewers", `${orgP}/busViewers/bus_ext`],
      ["members_owner", `${orgP}/members/${UID_OWNER}`],
      ["auditLog", `${orgP}/auditLog/aud_m11_1`],
    ];
    for (const [name, p] of readPaths) {
      await probe(`ext.m13.isolation.read_${name}.${tag}`, () => db.doc(p).get());
    }
    const writePaths = [
      ["students", `${s1P}/students/stu_m13_x`],
      ["marks", `${s1P}/marks/m_m13_x`],
      ["attendance", `${s1P}/attendance/att_m13_x`],
      ["classDiary", `${s1P}/classDiary/cd_m13_x`],
      ["teachers", `${orgP}/teachers/tchr_m13_x`],
      ["feeReceipts", `${orgP}/feeReceipts/rcpt_m13_x`],
      ["studentDocuments", `${orgP}/studentDocuments/stu_m13_x`],
      ["childSummaries", `${orgP}/childSummaries/ch_m13_x`],
      ["busViewers", `${orgP}/busViewers/bus_m13_ok`],
    ];
    for (const [name, p] of writePaths) {
      await probe(`ext.m13.isolation.write_${name}.${tag}`, () => db.doc(p).set({ blocked: true, updatedAt: ts }));
    }
  }

  // J. M14 Transport plan, requests, busSummaries plan metadata, route pinning & slot prices (103 additive probes)
  const m14Now = Date.now() - 1_000;
  const m14Future = m14Now + 30 * 86_400_000;
  const m14PlanDoc = `${orgP}/transportPlan/current`;
  const m14PlanOtherDoc = `${orgP}/transportPlan/other`;
  const m14ReqDoc = `${orgP}/transportPlanRequests/current`;
  const m14RoutesCol = `${orgP}/transportRoutes`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adb = ctx.firestore();
    await adb.doc(m14PlanDoc).set({
      schemaVersion: 1,
      busSlots: 1,
      vanSlots: 1,
      validUntilMs: m14Future,
      graceHours: 24,
      state: "ACTIVE",
      updatedAtMs: m14Now,
      note: "Diff seed",
      activatedBy: "vivekvishawkarma02@gmail.com",
    });
    await adb.doc(m14PlanOtherDoc).set({
      schemaVersion: 1,
      busSlots: 1,
      vanSlots: 0,
      validUntilMs: m14Future,
      graceHours: 24,
      state: "ACTIVE",
      updatedAtMs: m14Now,
    });
  });

  // J.1 transportPlan/current reads, wrong docId, list & client write blocks (38 probes)
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "TCHR_S", "FEE_CLERK", "LIBRARIAN", "GUARDIAN", "OUTSIDER", "ANON", "APP_OWNER"]) {
    await probe(`ext.m14.transportPlan.get.${r}`, () => c[r].doc(m14PlanDoc).get());
  }
  await probe("ext.m14.transportPlan.get.M13_DRV", () => m13c.DRV.doc(m14PlanDoc).get());
  await probe("ext.m14.transportPlan.get.M13_HLP", () => m13c.HLP.doc(m14PlanDoc).get());
  await probe("ext.m14.transportPlan.get_wrong_id.OWNER", () => c.OWNER.doc(m14PlanOtherDoc).get());
  await probe("ext.m14.transportPlan.get_wrong_id.S1_EDIT", () => c.S1_EDIT.doc(m14PlanOtherDoc).get());
  await probe("ext.m14.transportPlan.list.OWNER", () => c.OWNER.collection(`${orgP}/transportPlan`).get());
  await probe("ext.m14.transportPlan.list.S1_EDIT", () => c.S1_EDIT.collection(`${orgP}/transportPlan`).get());
  await probe("ext.m14.transportPlan.list.M13_DRV", () => m13c.DRV.collection(`${orgP}/transportPlan`).get());
  for (const [tag, db] of [
    ["OWNER", c.OWNER],
    ["ADMIN", c.ADMIN],
    ["S1_EDIT", c.S1_EDIT],
    ["APP_OWNER", c.APP_OWNER],
    ["M13_DRV", m13c.DRV],
    ["OUTSIDER", c.OUTSIDER],
  ]) {
    await probe(`ext.m14.transportPlan.create.${tag}`, () => db.doc(`${orgP}/transportPlan/custom1`).set({
      schemaVersion: 1, busSlots: 2, vanSlots: 1, validUntilMs: m14Future, graceHours: 24, state: "ACTIVE", updatedAtMs: m14Now,
    }));
    await probe(`ext.m14.transportPlan.update.${tag}`, () => db.doc(m14PlanDoc).update({ busSlots: 5 }));
    await probe(`ext.m14.transportPlan.delete.${tag}`, () => db.doc(m14PlanDoc).delete());
  }

  // J.2 transportPlanRequests/current access & validation (33 probes)
  const makeM14Req = (ov = {}) => ({
    schemaVersion: 1,
    requestedBusSlots: 2,
    requestedVanSlots: 1,
    months: 3,
    contactPhone: "+919876543210",
    note: "Call 10am-1pm",
    status: "requested",
    createdAtMs: m14Now - 500,
    updatedAtMs: m14Now,
    orgName: "Diff School",
    ownerName: "Owner User",
    ...ov,
  });
  for (const [tag, db] of [
    ["ADMIN", c.ADMIN],
    ["S1_EDIT", c.S1_EDIT],
    ["M13_DRV", m13c.DRV],
    ["OUTSIDER", c.OUTSIDER],
  ]) {
    await probe(`ext.m14.transportPlanReq.create.${tag}`, () => db.doc(m14ReqDoc).set(makeM14Req()));
  }
  await probe("ext.m14.transportPlanReq.create_wrong_id.OWNER", () => c.OWNER.doc(`${orgP}/transportPlanRequests/other`).set(makeM14Req()));
  await probe("ext.m14.transportPlanReq.create_ok.OWNER", () => c.OWNER.doc(m14ReqDoc).set(makeM14Req()));
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "NONE", "TCHR_S", "FEE_CLERK", "GUARDIAN", "OUTSIDER", "ANON"]) {
    await probe(`ext.m14.transportPlanReq.get.${r}`, () => c[r].doc(m14ReqDoc).get());
  }
  await probe("ext.m14.transportPlanReq.get.M13_DRV", () => m13c.DRV.doc(m14ReqDoc).get());
  await probe("ext.m14.transportPlanReq.get.M13_HLP", () => m13c.HLP.doc(m14ReqDoc).get());
  await probe("ext.m14.transportPlanReq.list.OWNER", () => c.OWNER.collection(`${orgP}/transportPlanRequests`).get());
  await probe("ext.m14.transportPlanReq.update_ok.OWNER", () => c.OWNER.doc(m14ReqDoc).update({
    requestedBusSlots: 4, months: 6, updatedAtMs: m14Now + 100,
  }));
  await probe("ext.m14.transportPlanReq.update.ADMIN", () => c.ADMIN.doc(m14ReqDoc).update({ requestedBusSlots: 9 }));
  await probe("ext.m14.transportPlanReq.update.S1_EDIT", () => c.S1_EDIT.doc(m14ReqDoc).update({ requestedBusSlots: 9 }));
  await probe("ext.m14.transportPlanReq.update.M13_DRV", () => m13c.DRV.doc(m14ReqDoc).update({ requestedBusSlots: 9 }));
  for (const [label, patch] of [
    ["slots11", { requestedBusSlots: 11 }],
    ["months2", { months: 2 }],
    ["badStatus", { status: "approved" }],
    ["badPhone", { contactPhone: "abc-123" }],
    ["note201", { note: "n".repeat(201) }],
    ["tsReversed", { createdAtMs: m14Now, updatedAtMs: m14Now - 10 }],
    ["extraKey", { priceRs: 99 }],
  ]) {
    await probe(`ext.m14.transportPlanReq.invalid_${label}.OWNER`, () => c.OWNER.doc(m14ReqDoc).set(makeM14Req(patch)));
  }
  await probe("ext.m14.transportPlanReq.delete.S1_EDIT", () => c.S1_EDIT.doc(m14ReqDoc).delete());
  await probe("ext.m14.transportPlanReq.delete.M13_DRV", () => m13c.DRV.doc(m14ReqDoc).delete());
  await probe("ext.m14.transportPlanReq.delete.OWNER", () => c.OWNER.doc(m14ReqDoc).delete());

  // J.3 busSummaries M14 optional plan keys (19 probes)
  const makeM14PlanFields = (ov = {}) => ({
    vehicleClass: "BUS",
    planTier: "PAID",
    gpsAllowed: true,
    adsRequired: false,
    planValidUntilMs: m14Future,
    planGraceUntilMs: m14Future + 24 * 3_600_000,
    planMessageCode: "",
    planPublishedAtMs: m14Now,
    ...ov,
  });
  await probe("ext.m14.busSummaries.create_paid_bus.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_paid`).set(
    makeBusMaxCaps("bus_m14_paid", { ...makeM14PlanFields() })
  ));
  await probe("ext.m14.busSummaries.create_paid_van.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/van_m14_paid`).set(
    makeBusMaxCaps("van_m14_paid", { ...makeM14PlanFields({ vehicleClass: "VAN" }) })
  ));
  await probe("ext.m14.busSummaries.create_free_van.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/van_m14_free`).set(
    makeBusMaxCaps("van_m14_free", {
      ...makeM14PlanFields({
        vehicleClass: "VAN", planTier: "FREE", gpsAllowed: false, adsRequired: true,
        planValidUntilMs: 0, planGraceUntilMs: 0, planMessageCode: "",
      }),
    })
  ));
  await probe("ext.m14.busSummaries.create_over_limit.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_ol`).set(
    makeBusMaxCaps("bus_m14_ol", {
      ...makeM14PlanFields({
        planTier: "OVER_LIMIT", gpsAllowed: false, adsRequired: true,
        planValidUntilMs: 0, planGraceUntilMs: 0, planMessageCode: "NOT_IN_PLAN",
      }),
    })
  ));
  await probe("ext.m14.busSummaries.create_over_limit_exp.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_exp`).set(
    makeBusMaxCaps("bus_m14_exp", {
      ...makeM14PlanFields({
        planTier: "OVER_LIMIT", gpsAllowed: false, adsRequired: true,
        planValidUntilMs: 0, planGraceUntilMs: 0, planMessageCode: "PLAN_EXPIRED",
      }),
    })
  ));
  await probe("ext.m14.busSummaries.create_legacy_no_plan.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_leg`).set(
    makeBusMaxCaps("bus_m14_leg")
  ));
  const { planPublishedAtMs: _omittedPub, ...m14PartialSeven } = makeM14PlanFields();
  await probe("ext.m14.busSummaries.invalid_partial_1.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_bad1`).set(
    makeBusMaxCaps("bus_m14_bad1", { planTier: "FREE" })
  ));
  await probe("ext.m14.busSummaries.invalid_partial_7.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_bad2`).set(
    makeBusMaxCaps("bus_m14_bad2", m14PartialSeven)
  ));
  for (const [label, extra] of [
    ["paid_no_gps", makeM14PlanFields({ gpsAllowed: false })],
    ["paid_with_ads", makeM14PlanFields({ adsRequired: true })],
    ["paid_zero_valid", makeM14PlanFields({ planValidUntilMs: 0, planGraceUntilMs: 0 })],
    ["paid_grace_lt_valid", makeM14PlanFields({ planGraceUntilMs: m14Future - 1 })],
    ["free_with_gps", makeM14PlanFields({ planTier: "FREE", gpsAllowed: true, adsRequired: true, planValidUntilMs: 0, planGraceUntilMs: 0 })],
    ["over_limit_no_ads", makeM14PlanFields({ planTier: "OVER_LIMIT", gpsAllowed: false, adsRequired: false, planValidUntilMs: 0, planGraceUntilMs: 0, planMessageCode: "NOT_IN_PLAN" })],
    ["free_with_valid", makeM14PlanFields({ planTier: "FREE", gpsAllowed: false, adsRequired: true, planValidUntilMs: m14Future, planGraceUntilMs: m14Future })],
    ["bad_vehicleClass", makeM14PlanFields({ vehicleClass: "AUTO" })],
    ["bad_messageCode", makeM14PlanFields({ planMessageCode: "OK" })],
    ["forbidden_price", makeM14PlanFields({ priceRs: 99 })],
  ]) {
    await probe(`ext.m14.busSummaries.invalid_${label}.S1_EDIT`, () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_m14_x_${label}`).set(
      makeBusMaxCaps(`bus_m14_x_${label}`, extra)
    ));
  }
  await probe("ext.m14.busSummaries.tamper_plan.M13_DRV", () => m13c.DRV.doc(`${orgP}/busSummaries/bus_m14_paid`).update({
    planTier: "FREE", updatedAtMs: m14Now + 200,
  }));

  // J.4 transportRoutes planPinned/createdAtMs & appConfig slot prices (13 probes)
  const makeM14Route = (uid, ov = {}) => ({
    schoolId: SCHOOL_1,
    routeName: "Route M14",
    vehicleNumber: "UP32 M14",
    vehicleType: "BUS",
    seatCapacity: 30,
    monthlyFeeRs: 600,
    driverName: "Ram",
    driverPhone: "9000000000",
    stops: [],
    active: true,
    updatedByUid: uid,
    updatedByName: "Staff",
    clientEditedAtMs: m14Now,
    updatedAt: ts,
    ...ov,
  });
  await probe("ext.m14.transportRoutes.create_pin_true.S1_EDIT", () => c.S1_EDIT.doc(`${m14RoutesCol}/rt_m14_s_bad`).set(
    makeM14Route(UID_S1_EDIT, { planPinned: true, createdAtMs: m14Now })
  ));
  await probe("ext.m14.transportRoutes.create_pin_false.S1_EDIT", () => c.S1_EDIT.doc(`${m14RoutesCol}/rt_m14_s_ok`).set(
    makeM14Route(UID_S1_EDIT, { planPinned: false, createdAtMs: m14Now })
  ));
  await probe("ext.m14.transportRoutes.update_pin_true.S1_EDIT", () => c.S1_EDIT.doc(`${m14RoutesCol}/rt_m14_s_ok`).update({
    planPinned: true, updatedByUid: UID_S1_EDIT, clientEditedAtMs: m14Now + 100, updatedAt: ts,
  }));
  await probe("ext.m14.transportRoutes.update_fee_keep_pin.S1_EDIT", () => c.S1_EDIT.doc(`${m14RoutesCol}/rt_m14_s_ok`).update({
    monthlyFeeRs: 750, planPinned: false, updatedByUid: UID_S1_EDIT, clientEditedAtMs: m14Now + 200, updatedAt: ts,
  }));
  await probe("ext.m14.transportRoutes.create_pin_true.OWNER", () => c.OWNER.doc(`${m14RoutesCol}/rt_m14_o_pin`).set(
    makeM14Route(UID_OWNER, { planPinned: true, createdAtMs: m14Now })
  ));
  await probe("ext.m14.transportRoutes.update_pin_true.OWNER", () => c.OWNER.doc(`${m14RoutesCol}/rt_m14_s_ok`).update({
    planPinned: true, updatedByUid: UID_OWNER, clientEditedAtMs: m14Now + 300, updatedAt: ts,
  }));
  await probe("ext.m14.transportRoutes.update_pin_false.OWNER", () => c.OWNER.doc(`${m14RoutesCol}/rt_m14_s_ok`).update({
    planPinned: false, updatedByUid: UID_OWNER, clientEditedAtMs: m14Now + 400, updatedAt: ts,
  }));
  await probe("ext.m14.transportRoutes.create_bad_createdAt.OWNER", () => c.OWNER.doc(`${m14RoutesCol}/rt_m14_bad_ts`).set(
    makeM14Route(UID_OWNER, { createdAtMs: -1 })
  ));
  await probe("ext.m14.appConfig.slot_prices_ok.APP_OWNER", () => c.APP_OWNER.doc("appConfig/adsConfig").update({
    bus_slot_price_rs: 99, van_slot_price_rs: 59, updatedAt: ts,
  }));
  await probe("ext.m14.appConfig.bus_price_zero.APP_OWNER", () => c.APP_OWNER.doc("appConfig/adsConfig").update({
    bus_slot_price_rs: 0, updatedAt: ts,
  }));
  await probe("ext.m14.appConfig.van_price_over.APP_OWNER", () => c.APP_OWNER.doc("appConfig/adsConfig").update({
    van_slot_price_rs: 10000, updatedAt: ts,
  }));
  await probe("ext.m14.appConfig.slot_prices.OWNER", () => c.OWNER.doc("appConfig/adsConfig").update({
    bus_slot_price_rs: 10, updatedAt: ts,
  }));
  await probe("ext.m14.appConfig.slot_prices.S1_EDIT", () => c.S1_EDIT.doc("appConfig/adsConfig").update({
    van_slot_price_rs: 10, updatedAt: ts,
  }));

  // =========================================================================
  // SECTION K (TASK M17): busRoutes + childSummaries M17 additive blocks (112 probes)
  // =========================================================================
  const m17Now = Date.now() - 1000;
  const ORG_OTHER = "org_m17_other";
  const m17BusKey = "bus_m17_route_1";
  const m17BusKey2 = "bus_m17_route_2";
  const m17RoutePath = `${orgP}/busRoutes/${m17BusKey}`;
  const m17RoutePath2 = `${orgP}/busRoutes/${m17BusKey2}`;
  const m17OtherOrgRoutePath = `organisations/${ORG_OTHER}/busRoutes/${m17BusKey}`;

  const makeM17Route = (busKey = m17BusKey, ov = {}) => ({
    schemaVersion: 1,
    orgId: ORG_ID,
    busKey,
    vehicleClass: "BUS",
    shifts: [
      {
        shift: "MORNING",
        stops: [
          { order: 1, stopId: "st_1", name: "Main Gate", timeLabel: "07:10", lat: 26.8467, lng: 80.9462 },
          { order: 2, stopId: "st_2", name: "Station Chowk", timeLabel: "07:25" },
        ],
      },
      {
        shift: "EVENING",
        stops: [
          { order: 1, stopId: "st_2", name: "Station Chowk", timeLabel: "" },
          { order: 2, stopId: "st_1", name: "Main Gate", timeLabel: "", lat: 26.8467, lng: 80.9462 },
        ],
      },
    ],
    updatedAtMs: m17Now,
    ...ov,
  });

  await testEnv.withSecurityRulesDisabled(async (adminCtx) => {
    const adb = adminCtx.firestore();
    await adb.doc(`${orgP}/busViewers/${m17BusKey}`).set({
      schemaVersion: 1,
      orgId: ORG_ID,
      busKey: m17BusKey,
      guardianUids: [UID_GUARDIAN],
      truncated: false,
      updatedAtMs: m17Now,
    });
    await adb.doc(m17RoutePath).set(makeM17Route(m17BusKey));
    await adb.doc(m17OtherOrgRoutePath).set(makeM17Route(m17BusKey, { orgId: ORG_OTHER }));
  });

  // K.1 busRoutes get/list across all roles + cross-org (28 probes)
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "S2_EDIT", "NONE", "TCHR_S", "FEE_CLERK", "LIBRARIAN", "ACADEMIC_MGR", "GUARDIAN", "GUARDIAN_NEW", "OUTSIDER", "ANON"]) {
    await probe(`ext.m17.busRoutes.get.${r}`, () => c[r].doc(m17RoutePath).get());
  }
  await probe("ext.m17.busRoutes.get.M13_DRV", () => m13c.DRV.doc(m17RoutePath).get());
  await probe("ext.m17.busRoutes.get.M13_HLP", () => m13c.HLP.doc(m17RoutePath).get());
  await probe("ext.m17.busRoutes.get_other_org.GUARDIAN", () => c.GUARDIAN.doc(m17OtherOrgRoutePath).get());
  await probe("ext.m17.busRoutes.get_other_org.OWNER", () => c.OWNER.doc(m17OtherOrgRoutePath).get());
  for (const r of ["OWNER", "ADMIN", "S1_EDIT", "S1_VIEW", "NONE", "TCHR_S", "GUARDIAN", "OUTSIDER", "ANON"]) {
    await probe(`ext.m17.busRoutes.list.${r}`, () => c[r].collection(`${orgP}/busRoutes`).get());
  }
  await probe("ext.m17.busRoutes.list.M13_DRV", () => m13c.DRV.collection(`${orgP}/busRoutes`).get());

  // K.2 busRoutes create/update/delete role matrix (18 probes)
  for (const [tag, db] of [
    ["OWNER", c.OWNER],
    ["ADMIN", c.ADMIN],
    ["S1_EDIT", c.S1_EDIT],
    ["S1_VIEW", c.S1_VIEW],
    ["NONE", c.NONE],
    ["TCHR_S", c.TCHR_S],
    ["FEE_CLERK", c.FEE_CLERK],
    ["GUARDIAN", c.GUARDIAN],
    ["OUTSIDER", c.OUTSIDER],
    ["M13_DRV", m13c.DRV],
    ["M13_HLP", m13c.HLP],
  ]) {
    await probe(`ext.m17.busRoutes.create.${tag}`, () => db.doc(`${orgP}/busRoutes/rt_cr_${tag}`).set(
      makeM17Route(`rt_cr_${tag}`, { vehicleClass: "VAN", truncated: false })
    ));
  }
  await probe("ext.m17.busRoutes.update_ok.S1_EDIT", () => c.S1_EDIT.doc(m17RoutePath).set(
    makeM17Route(m17BusKey, { shifts: [], updatedAtMs: m17Now + 100 })
  ));
  await probe("ext.m17.busRoutes.update_restore.OWNER", () => c.OWNER.doc(m17RoutePath).set(
    makeM17Route(m17BusKey, { updatedAtMs: m17Now + 200 })
  ));
  await probe("ext.m17.busRoutes.update.GUARDIAN", () => c.GUARDIAN.doc(m17RoutePath).update({ updatedAtMs: m17Now + 300 }));
  await probe("ext.m17.busRoutes.update.M13_DRV", () => m13c.DRV.doc(m17RoutePath).update({ updatedAtMs: m17Now + 300 }));
  await probe("ext.m17.busRoutes.delete_non_teardown.OWNER", () => c.OWNER.doc(m17RoutePath).delete());
  await probe("ext.m17.busRoutes.delete_non_teardown.S1_EDIT", () => c.S1_EDIT.doc(m17RoutePath).delete());
  await probe("ext.m17.busRoutes.delete_non_teardown.GUARDIAN", () => c.GUARDIAN.doc(m17RoutePath).delete());

  // K.3 busRoutes schema validation negative probes (16 probes)
  for (const [label, ov] of [
    ["bad_schemaVer", { schemaVersion: 2 }],
    ["wrong_orgId", { orgId: ORG_OTHER }],
    ["wrong_busKey", { busKey: "mismatch_bus" }],
    ["bad_vehicleClass", { vehicleClass: "TRUCK" }],
    ["extra_pii_key", { driverPhone: "9876543210" }],
    ["shifts_3", { shifts: [{ shift: "MORNING", stops: [] }, { shift: "EVENING", stops: [] }, { shift: "MORNING", stops: [] }] }],
    ["bad_shift_name", { shifts: [{ shift: "NOON", stops: [] }] }],
    ["stops_41", { shifts: [{ shift: "MORNING", stops: Array.from({ length: 41 }, (_, i) => ({ order: i + 1, name: `S${i}`, timeLabel: "07:00" })) }] }],
    ["partial_lat_only", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "07:00", lat: 26.8 }] }] }],
    ["partial_lng_only", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "07:00", lng: 80.9 }] }] }],
    ["lat_out_of_range", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "07:00", lat: 91.0, lng: 80.9 }] }] }],
    ["lng_out_of_range", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "07:00", lat: 26.8, lng: 181.0 }] }] }],
    ["bad_timeLabel", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "99:99" }] }] }],
    ["empty_stop_name", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "", timeLabel: "07:00" }] }] }],
    ["stop_extra_pii", { shifts: [{ shift: "MORNING", stops: [{ order: 1, name: "S1", timeLabel: "07:00", driverName: "Ram" }] }] }],
    ["bad_order_100", { shifts: [{ shift: "MORNING", stops: [{ order: 100, name: "S1", timeLabel: "07:00" }] }] }],
  ]) {
    await probe(`ext.m17.busRoutes.invalid_${label}.OWNER`, () => c.OWNER.doc(`${orgP}/busRoutes/rt_inv_${label}`).set(
      makeM17Route(`rt_inv_${label}`, ov)
    ));
  }

  // K.4 childSummaries M17 positive CREATE/UPDATE across roles + guardian read/deny (18 probes)
  const makeM17Child = (childKey, ov = {}) => ({
    schemaVersion: 1,
    orgId: ORG_ID,
    schoolId: SCHOOL_1,
    schoolDisplayName: "Main Campus",
    childKey,
    childName: "Aarav Sharma",
    className: "5",
    section: "A",
    rollNo: 7,
    status: "ACTIVE",
    readOnlyUntilMs: 0,
    guardianUids: [UID_GUARDIAN],
    updatedAtMs: m17Now,
    publishedAtMs: m17Now,
    summaryHash: "a1b2c3d4e5f60718293a4b5c6d7e8f90",
    truncated: false,
    attendance: { monthIso: "2026-12", present: 10, absent: 1, leave: 0, recentDays: [{ date: "2026-12-10", status: "P" }] },
    fees: { totalDue: 1200, nextDueDate: "2027-01-15", lastReceipts: [], pendingMonths: ["Jan"] },
    results: [{ examTitle: "UT1", totalObtained: 85, totalMax: 100, percent: 85, grade: "A", status: "PASS" }],
    notices: [{ id: "n1", date: "2026-12-10", title: "Sports Day", shortBody: "Wear white uniform.", pinned: true }],
    diary: Array.from({ length: 60 }, (_, i) => ({
      id: `d_${i}`, date: "2026-12-10", subject: "Maths", shortText: `HW ${i}`, kind: "HOMEWORK", dueDate: "2026-12-12",
    })),
    transport: {
      busName: "North Bus",
      busNumber: "UP32 AB 1234",
      stopName: "Station Chowk",
      busKey: m17BusKey,
      stopId: "st_2",
      pickupOrder: 2,
      dropOrder: 1,
      shift: "BOTH",
      pickupTime: "07:25",
      dropTime: "14:40",
    },
    timetable: {
      updatedAtMs: m17Now,
      days: [
        { day: 1, periods: [{ n: 1, subject: "Maths", time: "08:00-08:40" }, { n: 2, subject: "Hindi", time: "08:40-09:20", breakAfter: true }] },
        { day: 2, periods: [{ n: 1, subject: "Science", time: "08:00-08:40" }] },
      ],
    },
    calendar: [
      { dateIso: "2026-12-25", title: "Christmas", kind: "HOLIDAY" },
      { dateIso: "2027-01-01", endDateIso: "2027-01-05", title: "Winter Break", kind: "HOLIDAY" },
      { dateIso: "2027-01-15", title: "Term 2 PTM", kind: "PTM" },
      { dateIso: "2027-01-20", endDateIso: "2027-01-25", title: "Unit Test 3", kind: "EXAM" },
      { dateIso: "2027-02-10", title: "Science Fair", kind: "EVENT" },
    ],
    ...ov,
  });

  for (const [tag, db] of [
    ["OWNER", c.OWNER],
    ["S1_EDIT", c.S1_EDIT],
    ["LIBRARIAN", c.LIBRARIAN],
    ["ACADEMIC_MGR", c.ACADEMIC_MGR],
    ["TCHR_S", c.TCHR_S],
  ]) {
    const ck = `ch_m17_${tag}`;
    await probe(`ext.m17.childSummaries.create_rich.${tag}`, () => db.doc(`${orgP}/childSummaries/${ck}`).set(makeM17Child(ck)));
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().doc(`${orgP}/childSummaries/${ck}`).set(makeM17Child(ck));
    });
    await probe(`ext.m17.childSummaries.update_rich.${tag}`, () => db.doc(`${orgP}/childSummaries/${ck}`).set(
      makeM17Child(ck, { summaryHash: "f0e1d2c3b4a59687", updatedAtMs: m17Now + 100 })
    ));
  }
  await probe("ext.m17.childSummaries.get_rich.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m17_OWNER`).get());
  await probe("ext.m17.childSummaries.get_rich.GUARDIAN_NEW", () => c.GUARDIAN_NEW.doc(`${orgP}/childSummaries/ch_m17_OWNER`).get());
  await probe("ext.m17.childSummaries.get_rich.M13_DRV", () => m13c.DRV.doc(`${orgP}/childSummaries/ch_m17_OWNER`).get());
  await probe("ext.m17.childSummaries.get_rich.OUTSIDER", () => c.OUTSIDER.doc(`${orgP}/childSummaries/ch_m17_OWNER`).get());
  await probe("ext.m17.childSummaries.update_calendar.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m17_OWNER`).update({ calendar: [] }));
  await probe("ext.m17.childSummaries.update_timetable.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_m17_OWNER`).update({
    timetable: { updatedAtMs: m17Now + 200, days: [] },
  }));
  await probe("ext.m17.childSummaries.create_rich.M13_DRV", () => m13c.DRV.doc(`${orgP}/childSummaries/ch_m17_drv`).set(makeM17Child("ch_m17_drv")));
  await probe("ext.m17.childSummaries.create_rich.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/childSummaries/ch_m17_v`).set(makeM17Child("ch_m17_v")));

  // K.5 childSummaries M17 negative validation probes (32 probes)
  const m17ChildInvalids = [
    ["diary_61", { diary: Array.from({ length: 61 }, (_, i) => ({ id: `d_${i}`, date: "2026-12-10", subject: "Maths", shortText: `H${i}` })) }],
    ["tr_bad_shift", { transport: { busName: "B", busNumber: "U", stopName: "S", shift: "MIDDAY" } }],
    ["tr_pickupOrder_neg", { transport: { busName: "B", busNumber: "U", stopName: "S", pickupOrder: -1 } }],
    ["tr_pickupOrder_100", { transport: { busName: "B", busNumber: "U", stopName: "S", pickupOrder: 100 } }],
    ["tr_dropOrder_100", { transport: { busName: "B", busNumber: "U", stopName: "S", dropOrder: 100 } }],
    ["tr_bad_pickupTime", { transport: { busName: "B", busNumber: "U", stopName: "S", pickupTime: "24:00" } }],
    ["tr_bad_dropTime", { transport: { busName: "B", busNumber: "U", stopName: "S", dropTime: "7:30" } }],
    ["tr_stopId_65", { transport: { busName: "B", busNumber: "U", stopName: "S", stopId: "s".repeat(65) } }],
    ["tr_extra_driverPhone", { transport: { busName: "B", busNumber: "U", stopName: "S", driverPhone: "9999999999" } }],
    ["tt_not_map", { timetable: [] }],
    ["tt_extra_key", { timetable: { updatedAtMs: m17Now, days: [], teacherName: "Mr X" } }],
    ["tt_bad_updatedAt", { timetable: { updatedAtMs: 100, days: [] } }],
    ["tt_8_days", { timetable: { updatedAtMs: m17Now, days: Array.from({ length: 8 }, (_, i) => ({ day: (i % 7) + 1, periods: [] })) } }],
    ["tt_day_0", { timetable: { updatedAtMs: m17Now, days: [{ day: 0, periods: [] }] } }],
    ["tt_day_8", { timetable: { updatedAtMs: m17Now, days: [{ day: 8, periods: [] }] } }],
    ["tt_day_extra_key", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [], label: "Mon" }] } }],
    ["tt_11_periods", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: Array.from({ length: 11 }, (_, i) => ({ n: i + 1, subject: "M", time: "" })) }] } }],
    ["tt_period_n_0", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 0, subject: "M", time: "" }] }] } }],
    ["tt_period_n_13", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 13, subject: "M", time: "" }] }] } }],
    ["tt_period_subj_41", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 1, subject: "A".repeat(41), time: "" }] }] } }],
    ["tt_period_time_12", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 1, subject: "M", time: "08:00-08:400" }] }] } }],
    ["tt_period_teacher_pii", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 1, subject: "M", time: "", teacherName: "Ms Rao" }] }] } }],
    ["tt_period_bad_break", { timetable: { updatedAtMs: m17Now, days: [{ day: 1, periods: [{ n: 1, subject: "M", time: "", breakAfter: "yes" }] }] } }],
    ["cal_not_list", { calendar: { items: [] } }],
    ["cal_21_items", { calendar: Array.from({ length: 21 }, (_, i) => ({ dateIso: `2027-01-${String((i % 28) + 1).padStart(2, "0")}`, title: `E${i}`, kind: "EVENT" })) }],
    ["cal_bad_kind", { calendar: [{ dateIso: "2027-01-10", title: "X", kind: "VACATION" }] }],
    ["cal_bad_dateIso", { calendar: [{ dateIso: "2027/01/10", title: "X", kind: "HOLIDAY" }] }],
    ["cal_bad_endDateIso", { calendar: [{ dateIso: "2027-01-10", endDateIso: "invalid", title: "X", kind: "HOLIDAY" }] }],
    ["cal_end_lt_start", { calendar: [{ dateIso: "2027-01-15", endDateIso: "2027-01-10", title: "X", kind: "HOLIDAY" }] }],
    ["cal_empty_title", { calendar: [{ dateIso: "2027-01-10", title: "", kind: "HOLIDAY" }] }],
    ["cal_title_61", { calendar: [{ dateIso: "2027-01-10", title: "T".repeat(61), kind: "HOLIDAY" }] }],
    ["cal_extra_room", { calendar: [{ dateIso: "2027-01-10", title: "Exam", kind: "EXAM", roomNo: "R1" }] }],
  ];
  for (const [label, ov] of m17ChildInvalids) {
    await probe(`ext.m17.childSummaries.invalid_${label}.OWNER`, () => c.OWNER.doc(`${orgP}/childSummaries/ch_m17_bad_${label}`).set(
      makeM17Child(`ch_m17_bad_${label}`, ov)
    ));
  }

  // TASK D1 Part B: PM-1, PM-2, PM-3, PM-8, PM-9 allow + deny probes
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`${orgP}/teacherScopes/${UID_TEACHER_SCOPED}`).set({
      uid: UID_TEACHER_SCOPED, teacherId: "tchr_scoped", teacherName: "Scoped Teacher",
      assignedClassSectionSubjects: [`${SCHOOL_1}|5|A|Maths`],
      classTeacherSections: [`${SCHOOL_1}|5|A`],
      updatedByUid: UID_OWNER, updatedAt: ts,
    });
    await db.doc(`${s1P}/students/stu_pm2_del`).set({
      schoolId: SCHOOL_1, classId: "c5", session: "2026-2027", admNo: "PM2", name: "Del Stu",
      fatherName: "F", motherName: "M", dob: "2015-01-01", mobile: "9000", address: "Addr",
      photoBase64: "", className: "5", section: "A", rollNo: 20, sample: false, createdAt: ts, updatedAt: ts,
    });
    await db.doc(`${orgP}/teachers/tchr_pm8_del`).set({
      name: "Del Teacher", mobile: "9", email: "d@s.co", photoBase64: "", subjects: ["Eng"], schoolIds: [SCHOOL_1],
      maxPeriodsPerDay: 6, maxConsecutivePeriods: 3, weeklyOffDays: ["SUN"], active: true, linkedMemberUid: "", createdAt: ts, updatedAt: ts,
    });
    await db.doc(`${orgP}/teacherLeaves/lv_pm9_del`).set({
      teacherId: "tchr_scoped", teacherName: "S", startDate: todayIso, endDate: todayIso, reasonType: "SICK", reasonNote: "Fever",
      halfDay: false, halfDaySlotIds: [], status: "PENDING", requestedByUid: UID_S1_EDIT, requestedByName: "S1E",
      approvedByUid: "", approvedByName: "", approvedAtMs: 0, updatedByUid: UID_S1_EDIT, updatedByName: "S1E", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await db.doc(`${orgP}/documentTypes/dt_pm9_del`).set({
      schoolId: SCHOOL_1, name: "Del Doc Type", code: "DDT", applicableTo: "ALL", mandatory: false,
      active: true, sortOrder: 9, updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
    await db.doc(`${orgP}/feeStructures/fstr_${SCHOOL_1}_2026-2027`).set({
      schoolId: SCHOOL_1, session: "2026-2027", monthOrder: ["APR"], chargedTuitionMonths: ["APR"], chargedTransportMonths: ["APR"],
      tuitionByClassAndMonth: {}, examFees: [], optionalCatalogue: [], frozenPastCellAmountsByClass: {},
      maxConcessionPercentWithoutAdminApproval: 5, messageTemplates: {},
      updatedByUid: UID_OWNER, updatedByName: "Owner", clientEditedAtMs: 1000, createdAt: ts, updatedAt: ts,
    });
  });

  // PM-1: dynamic concession cap from feeStructures/fstr_{schoolId}_{session}
  await probe("pm1.feeReceipts.cap5_high_no_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_pm1_c5_bad`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 100, "", "")
  ));
  await probe("pm1.feeReceipts.cap5_low_no_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_pm1_c5_ok`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 40, "", "")
  ));
  await probe("pm1.feeReceipts.cap5_high_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_pm1_c5_app`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 100, UID_OWNER, "Owner")
  ));
  await probe("pm1.feeReceipts.cap5_high.OWNER", () => c.OWNER.doc(`${orgP}/feeReceipts/rcpt_pm1_c5_own`).set(
    makeRcpt(UID_OWNER, "Owner", 400, "", "")
  ));
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`${orgP}/feeStructures/fstr_${SCHOOL_1}_2026-2027`).update({
      maxConcessionPercentWithoutAdminApproval: 30,
    });
  });
  await probe("pm1.feeReceipts.cap30_mid_no_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_pm1_c30_ok`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 250, "", "")
  ));
  await probe("pm1.feeReceipts.cap30_high_no_appr.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/feeReceipts/rcpt_pm1_c30_bad`).set(
    makeRcpt(UID_S1_EDIT, "S1E", 350, "", "")
  ));

  // PM-2: students delete Owner-only
  await probe("pm2.students.delete.ADMIN", () => c.ADMIN.doc(`${s1P}/students/stu_pm2_del`).delete());
  await probe("pm2.students.delete.OWNER", () => c.OWNER.doc(`${s1P}/students/stu_pm2_del`).delete());

  // PM-3: studentRemarks & parentMeetings Teacher write strictly scoped to classTeacherSections
  await probe("pm3.studentRemarks.update_followup_scoped.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarks/rem_1`).update({
    followUpCompleted: true, followUpCompletedNote: "Scoped OK", updatedAtMs: 2500, updatedAt: ts,
  }));
  const makePmRemark = (cls, sec, uid, name) => ({
    schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentAdmNo: "A1", studentName: "Aarav",
    className: cls, section: sec, rollNo: 1, dateIso: todayIso, category: "Discipline", note: "Note text",
    followUpDateIso: "", followUpCompleted: false, followUpCompletedNote: "",
    status: "ACTIVE", cancelledReason: "", cancelledByUid: "", cancelledByName: "", cancelledAtMs: 0,
    authorUid: uid, authorName: name, createdAtMs: 2500, updatedAtMs: 2500, createdAt: ts, updatedAt: ts,
  });
  await probe("pm3.studentRemarks.create_own_class.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarks/rem_pm3_own`).set(
    makePmRemark("5", "A", UID_TEACHER_SCOPED, "Scoped")
  ));
  await probe("pm3.studentRemarks.create_other_class.TCHR_S", () => c.TCHR_S.doc(`${orgP}/studentRemarks/rem_pm3_bad`).set(
    makePmRemark("6", "B", UID_TEACHER_SCOPED, "Scoped")
  ));
  await probe("pm3.studentRemarks.create_other_class.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/studentRemarks/rem_pm3_s1e`).set(
    makePmRemark("6", "B", UID_S1_EDIT, "S1E")
  ));
  const makePmPtm = (cls, sec, uid, name) => ({
    schoolId: SCHOOL_1, session: "2026-2027", title: "Class PTM", dateIso: todayIso, timeLabel: "10:00 AM",
    className: cls, section: sec, agenda: "Review", entries: [],
    createdByUid: uid, createdByName: name, createdAtMs: 2500, updatedAtMs: 2500, createdAt: ts, updatedAt: ts,
  });
  await probe("pm3.parentMeetings.create_own_class.TCHR_S", () => c.TCHR_S.doc(`${orgP}/parentMeetings/pm_pm3_own`).set(
    makePmPtm("5", "A", UID_TEACHER_SCOPED, "Scoped")
  ));
  await probe("pm3.parentMeetings.create_other_class.TCHR_S", () => c.TCHR_S.doc(`${orgP}/parentMeetings/pm_pm3_bad`).set(
    makePmPtm("6", "B", UID_TEACHER_SCOPED, "Scoped")
  ));

  // PM-8: teachers delete Owner-only
  await probe("pm8.teachers.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/teachers/tchr_pm8_del`).delete());
  await probe("pm8.teachers.delete.OWNER", () => c.OWNER.doc(`${orgP}/teachers/tchr_pm8_del`).delete());

  // PM-9: teacherLeaves & documentTypes delete Owner-only
  await probe("pm9.teacherLeaves.delete.ADMIN", () => c.ADMIN.doc(`${orgP}/teacherLeaves/lv_pm9_del`).delete());
  await probe("pm9.teacherLeaves.delete.OWNER", () => c.OWNER.doc(`${orgP}/teacherLeaves/lv_pm9_del`).delete());
  await probe("pm9.documentTypes.delete.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/documentTypes/dt_pm9_del`).delete());
  await probe("pm9.documentTypes.delete.OWNER", () => c.OWNER.doc(`${orgP}/documentTypes/dt_pm9_del`).delete());

  // D7a — BUS CONTRACT v1.1 (32 probes: shift-aware childBusStatus IDs, helper co-marking, 120 roster/trip caps, busLive statusCode/statusNoteCode)
  const d7aNow = Date.now() - 500;
  const d7aTodayIso = m12Today;
  const d7aTodayCompact = m12Compact(d7aTodayIso);
  const d7aNextCompact = m12Compact(m12IstIso(1));
  const d7aDocM = `ch_active_${d7aTodayCompact}_M`;
  const d7aDocE = `ch_active_${d7aTodayCompact}_E`;
  const d7aWaitM = `ch_active_${d7aNextCompact}_M`;
  const d7aWaitE = `ch_active_${d7aNextCompact}_E`;
  const d7aWaitBad = `ch_active_${d7aNextCompact}_X`;

  // Shift-aware create + dual shift coexistence + suffix/shift lock + helper co-marking
  await probe("ext.d7a.childBusStatus.create_m.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${d7aDocM}`).set(
    makeM12Boarding("ch_active", "bus_m13_ok", UID_M13_DRV, { date: d7aTodayIso, shift: "MORNING" })
  ));
  await probe("ext.d7a.childBusStatus.create_e.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/${d7aDocE}`).set(
    makeM12Boarding("ch_active", "bus_m13_ok", UID_M13_HLP, { date: d7aTodayIso, shift: "EVENING" })
  ));
  await probe("ext.d7a.childBusStatus.create_m_wrong_shift.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/stu_2_${d7aTodayCompact}_M`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_DRV, { date: d7aTodayIso, shift: "EVENING" })
  ));
  await probe("ext.d7a.childBusStatus.create_e_wrong_shift.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/stu_2_${d7aTodayCompact}_E`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_HLP, { date: d7aTodayIso, shift: "MORNING" })
  ));
  await probe("ext.d7a.childBusStatus.create_bad_suffix.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/stu_2_${d7aTodayCompact}_X`).set(
    makeM12Boarding("stu_2", "bus_m13_ok", UID_M13_DRV, { date: d7aTodayIso, shift: "MORNING" })
  ));
  // Crew co-marking (HLP updates DRV's morning doc, DRV updates HLP's evening doc, unlinked & driverUid tamper denied)
  await probe("ext.d7a.childBusStatus.co_update_m.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/${d7aDocM}`).update({
    status: "DROPPED", droppedAtMs: d7aNow, droppedStopOrder: 3, updatedAtMs: d7aNow, serverTime: svTs,
  }));
  await probe("ext.d7a.childBusStatus.co_update_e.DRV", () => m13c.DRV.doc(`${orgP}/childBusStatus/${d7aDocE}`).update({
    status: "DROPPED", droppedAtMs: d7aNow, droppedStopOrder: 4, updatedAtMs: d7aNow, serverTime: svTs,
  }));
  await probe("ext.d7a.childBusStatus.co_update_tamper_uid.HLP", () => m13c.HLP.doc(`${orgP}/childBusStatus/${d7aDocM}`).update({
    driverUid: UID_M13_HLP, updatedAtMs: d7aNow + 100, serverTime: svTs,
  }));
  await probe("ext.d7a.childBusStatus.co_update_unlinked.UNL", () => m13c.UNL.doc(`${orgP}/childBusStatus/${d7aDocM}`).update({
    status: "BOARDED", updatedAtMs: d7aNow + 100, serverTime: svTs,
  }));
  // Guardian missing-doc & existing-doc reads for _M / _E
  await probe("ext.d7a.childBusStatus.get_waiting_m.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childBusStatus/${d7aWaitM}`).get());
  await probe("ext.d7a.childBusStatus.get_waiting_e.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childBusStatus/${d7aWaitE}`).get());
  await probe("ext.d7a.childBusStatus.get_waiting_bad_suffix.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childBusStatus/${d7aWaitBad}`).get());
  await probe("ext.d7a.childBusStatus.get_waiting_m.NON_GUARDIAN", () => c.NON_GUARDIAN.doc(`${orgP}/childBusStatus/${d7aWaitM}`).get());
  await probe("ext.d7a.childBusStatus.get_existing_m.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childBusStatus/${d7aDocM}`).get());
  await probe("ext.d7a.childBusStatus.get_existing_e.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childBusStatus/${d7aDocE}`).get());

  // 120-student cap on busSummaries.childKeys and busTrips counts
  await probe("ext.d7a.busSummaries.childKeys_120.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_d7a_ck120`).set(
    makeBusMaxCaps("bus_d7a_ck120", { childKeys: Array.from({ length: 120 }, (_, i) => `stu_${i}`), childKeysTruncated: false })
  ));
  await probe("ext.d7a.busSummaries.childKeys_121.S1_EDIT", () => c.S1_EDIT.doc(`${orgP}/busSummaries/bus_d7a_ck121`).set(
    makeBusMaxCaps("bus_d7a_ck121", { childKeys: Array.from({ length: 121 }, (_, i) => `stu_${i}`), childKeysTruncated: true })
  ));
  await probe("ext.d7a.busTrips.boarded_120.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPD7A000120`).set(
    makeM12Trip("bus_m13_ok", "TRPD7A000120", UID_M13_DRV, { boardedCount: 120, droppedCount: 118, absentCount: 2 })
  ));
  await probe("ext.d7a.busTrips.boarded_121.DRV", () => m13c.DRV.doc(`${orgP}/busTrips/bus_m13_ok_TRPD7A000121`).set(
    makeM12Trip("bus_m13_ok", "TRPD7A000121", UID_M13_DRV, { boardedCount: 121 })
  ));

  // busLive optional statusCode & statusNoteCode (ALLOW valid RUNNING/DELAYED/BREAKDOWN/ENDED, DENY mismatches/notes on ENDED)
  await probe("ext.d7a.busLive.start_delayed_traffic.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_ok", driverUid: UID_M13_DRV, tripId: "TRPD7ALIVE01", shift: "MORNING",
    status: "RUNNING", statusCode: "DELAYED", statusNoteCode: "TRAFFIC",
    lat: 28.6279, lng: 77.3649, accuracyM: 12, startedAtMs: d7aNow - 1000, updatedAtMs: d7aNow, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.update_breakdown_tyre.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    statusCode: "BREAKDOWN", statusNoteCode: "TYRE", updatedAtMs: d7aNow + 100, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.update_clear_note_running.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    statusCode: "RUNNING", statusNoteCode: delF, updatedAtMs: d7aNow + 200, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.update_bad_statusCode_value.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    statusCode: "STOPPED", updatedAtMs: d7aNow + 250, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.update_bad_noteCode_value.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    statusNoteCode: "FREE_TEXT_PII", updatedAtMs: d7aNow + 260, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.update_running_with_ended_code.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    statusCode: "ENDED", updatedAtMs: d7aNow + 270, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.end_with_running_code.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    status: "ENDED", statusCode: "DELAYED", updatedAtMs: d7aNow + 280, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF, statusNoteCode: delF,
  }));
  await probe("ext.d7a.busLive.end_with_noteCode_kept.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    status: "ENDED", statusCode: "ENDED", statusNoteCode: "TRAFFIC", updatedAtMs: d7aNow + 290, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));
  await probe("ext.d7a.busLive.end_with_statusCode_ended.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    status: "ENDED", statusCode: "ENDED", updatedAtMs: d7aNow + 300, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF, statusNoteCode: delF,
  }));
  await probe("ext.d7a.busLive.get_ended.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/busLive/bus_m13_ok`).get());
  await probe("ext.d7a.busLive.get_ended.OUTSIDER", () => c.OUTSIDER.doc(`${orgP}/busLive/bus_m13_ok`).get());
  await probe("ext.d7a.busLive.start_v1_no_statusCode.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).set({
    schemaVersion: 1, orgId: ORG_ID, busKey: "bus_m13_ok", driverUid: UID_M13_DRV, tripId: "TRPD7ALIVE02", shift: "EVENING",
    status: "RUNNING", lat: 28.628, lng: 77.365, accuracyM: 10, startedAtMs: d7aNow + 400, updatedAtMs: d7aNow + 400, serverTime: svTs,
  }));
  await probe("ext.d7a.busLive.end_v1_10keys.DRV", () => m13c.DRV.doc(`${orgP}/busLive/bus_m13_ok`).update({
    status: "ENDED", updatedAtMs: d7aNow + 500, serverTime: svTs,
    lat: delF, lng: delF, accuracyM: delF, speedKmh: delF, headingDeg: delF, nextStopOrder: delF, atStop: delF,
  }));

  // D6-1c: Session promotion continuity probes (P0 + P1 + tightened x8)
  const d6Now = Date.now() - 2000;
  const makeD6Child = (childKey, ov = {}) => ({
    schemaVersion: 1, orgId: ORG_ID, schoolId: SCHOOL_1, schoolDisplayName: "Main Campus",
    childKey, childName: "Aarav Sharma", className: "5", section: "A", rollNo: 1,
    status: "ACTIVE", readOnlyUntilMs: 0, guardianUids: [],
    updatedAtMs: d6Now, publishedAtMs: d6Now, summaryHash: "0123456789abcdef0123456789abcdef", truncated: false,
    attendance: { monthIso: "2026-12", present: 0, absent: 0, leave: 0, recentDays: [] },
    fees: { totalDue: 0, nextDueDate: "", lastReceipts: [], pendingMonths: [] },
    results: [], notices: [], diary: [],
    ...ov,
  });
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`${orgP}/childSummaries/ch_d6_old`).set(makeD6Child("ch_d6_old", {
      studentRootId: "sroot_d6_1",
      guardianUids: [UID_GUARDIAN],
    }));
  });
  await probe("ext.d6.childSummaries.regular_create_nonempty.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_reg_bad`).set(
    makeD6Child("ch_d6_reg_bad", { guardianUids: [UID_GUARDIAN] })
  ));
  await probe("ext.d6.childSummaries.carry_bad_name.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_bad_name`).set(
    makeD6Child("ch_d6_bad_name", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN], childName: 12345 })
  ));
  await probe("ext.d6.childSummaries.carry_bad_status.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_bad_status`).set(
    makeD6Child("ch_d6_bad_status", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN], status: "BOGUS_STATUS" })
  ));
  await probe("ext.d6.childSummaries.carry_dup_uid.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_dup_uid`).set(
    makeD6Child("ch_d6_dup_uid", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN, UID_GUARDIAN] })
  ));
  await probe("ext.d6.childSummaries.carry_no_perm.S1_VIEW", () => c.S1_VIEW.doc(`${orgP}/childSummaries/ch_d6_noperm`).set(
    makeD6Child("ch_d6_noperm", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN] })
  ));
  await probe("ext.d6.childSummaries.carry_guardian.GUARDIAN", () => c.GUARDIAN.doc(`${orgP}/childSummaries/ch_d6_gd`).set(
    makeD6Child("ch_d6_gd", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN] })
  ));
  await probe("ext.d6.childSummaries.detach_missing_new.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_old`).update({
    guardianUids: [], promotedToChildKey: "ch_d6_missing", updatedAtMs: d6Now + 100,
  }));
  await probe("ext.d6.childSummaries.carry_ok.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_new`).set(
    makeD6Child("ch_d6_new", { studentRootId: "sroot_d6_1", promotedFromChildKey: "ch_d6_old", guardianUids: [UID_GUARDIAN] })
  ));
  await probe("ext.d6.childSummaries.detach_ok.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_old`).update({
    guardianUids: [], promotedToChildKey: "ch_d6_new", updatedAtMs: d6Now + 200,
  }));
  await probe("ext.d6.childSummaries.undo_ok.OWNER", () => c.OWNER.doc(`${orgP}/childSummaries/ch_d6_old`).update({
    guardianUids: [UID_GUARDIAN], promotedToChildKey: "", updatedAtMs: d6Now + 300,
  }));

  if (WRITE_SNAPSHOT) {
    fs.mkdirSync(path.dirname(SNAPSHOT_PATH), { recursive: true });
    fs.writeFileSync(SNAPSHOT_PATH, JSON.stringify(recorded, null, 2) + "\n", "utf8");
    console.log(`Wrote ${Object.keys(recorded).length} decision snapshot entries to ${SNAPSHOT_PATH}`);
  } else {
    assert.ok(fs.existsSync(SNAPSHOT_PATH), `Missing snapshot file at ${SNAPSHOT_PATH}`);
    const expected = JSON.parse(fs.readFileSync(SNAPSHOT_PATH, "utf8"));
    const expectedKeys = Object.keys(expected).sort();
    const actualKeys = Object.keys(recorded).sort();
    assert.deepEqual(actualKeys, expectedKeys, "Mismatch in tested differential case keys");
    const diffs = [];
    for (const k of expectedKeys) {
      if (recorded[k] !== expected[k]) {
        diffs.push(`${k}: expected=${expected[k]} actual=${recorded[k]}`);
      }
    }
    assert.equal(diffs.length, 0, `Differential mismatch(es) found (${diffs.length}/${expectedKeys.length}):\n` + diffs.join("\n"));
    console.log(`Differential equivalence VERIFIED: ${expectedKeys.length}/${expectedKeys.length} identical decisions.`);
  }
});
