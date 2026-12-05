/**
 * Task J1: Comprehensive Firestore Security Rules Emulator Tests for:
 *  1. Strict per-module access across ALL 23 modules:
 *       - `none` cannot read
 *       - `view` can read and cannot write
 *       - reducing permission immediately revokes access on the next request
 *  2. Outsider and pending-applicant zero-data isolation
 *  3. Join request lifecycle (submit with phone + message, reject with optional reason,
 *     applicant reads reason & re-applies clearing reason, applicant cancels)
 *  4. Role approval, customRoleName/savedRoleId, Owner-only Admin creation/promotion,
 *     Owner-only Salary grant, and zero self-escalation
 *  5. Saved Roles (`savedRoles/{roleId}`) CRUD security + `savedRole` audit log
 *  6. Immediate revocation upon member removal & Owner edit/delete protection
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

const ORG_ID = "org_j1_sec";
const SCHOOL_1 = "sch_j1_01";

const OWNER_UID = "uid_j1_owner";
const ADMIN_UID = "uid_j1_admin";
const TEACHER_UID = "uid_j1_teacher";
const VIEWER_UID = "uid_j1_viewer";
const NO_ACCESS_UID = "uid_j1_noaccess";
const APPLICANT_UID = "uid_j1_applicant";
const OUTSIDER_UID = "uid_j1_outsider";

const ALL_MODULES = [
  "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
  "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
  "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
  "classDiary", "studentRemarks", "gate",
];

function perms(overrides = {}) {
  const out = {};
  for (const k of ALL_MODULES) out[k] = "none";
  return { ...out, ...overrides };
}

function allEditPerms(includeSalary = false) {
  const out = {};
  for (const k of ALL_MODULES) {
    if (k === "salary") out[k] = includeSalary ? "edit" : "none";
    else if (k === "resultAnalysis") out[k] = "view";
    else out[k] = "edit";
  }
  return out;
}

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function memberDoc(uid, role, permissions, extra = {}) {
  const ts = pastTs(10000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9000000000",
    role,
    status: "active",
    allSchools: true,
    schools: [],
    permissions,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
    ...extra,
  };
}

let testEnv;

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
    const ts = pastTs(20000);
    const orgRef = db.collection("organisations").doc(ORG_ID);
    await orgRef.set({
      name: "Sunrise Academy",
      code: "sunrise-j1",
      ownerUid: OWNER_UID,
      contactMobile: "9876543210",
      contactEmail: "admin@sunrise.test",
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
    await orgRef.collection("schools").doc(SCHOOL_1).set({
      schoolKey: SCHOOL_1,
      name: "Main Campus",
      address: "100 Main Road",
      mobile: "9876543210",
      email: "main@sunrise.test",
      logoBase64: "",
      active: true,
      classGroups: [],
      classes: [],
      createdAt: ts,
      updatedAt: ts,
    });

    await orgRef.collection("members").doc(OWNER_UID).set(memberDoc(OWNER_UID, "OWNER", allEditPerms(true)));
    await orgRef.collection("members").doc(ADMIN_UID).set(memberDoc(ADMIN_UID, "ADMIN", allEditPerms(false)));
    await orgRef.collection("members").doc(TEACHER_UID).set(
      memberDoc(TEACHER_UID, "TEACHER", perms({ students: "view", marks: "edit", coScholastic: "edit" }))
    );
    await orgRef.collection("members").doc(NO_ACCESS_UID).set(memberDoc(NO_ACCESS_UID, "OTHER", perms()));

    // Seed one representative document for every one of the 23 modules
    const schRef = orgRef.collection("schools").doc(SCHOOL_1);
    await schRef.collection("students").doc("stu_1").set({
      schoolId: SCHOOL_1, classId: "cls_1", session: "2026-2027", admNo: "A001", name: "Aarav",
      fatherName: "Raj", motherName: "Sita", dob: "2016-01-01", mobile: "9999999999",
      address: "Road 1", photoBase64: "", className: "5th", section: "A", rollNo: 1,
      sample: false, createdAt: ts, updatedAt: ts,
    });
    await schRef.collection("marks").doc("mark_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, className: "5th", subjectName: "MATH",
      componentKey: "T1_EXAM", rawValue: "50", updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await schRef.collection("coScholastic").doc("co_1").set({
      studentId: "stu_1", schoolId: SCHOOL_1, termNo: 1, areaCode: "WORK", grade: "A",
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("timetableCells").doc("cell_1").set({
      schoolId: SCHOOL_1, dayOfWeek: "MON", periodIndex: 1, className: "5th", section: "A",
      subjectName: "MATH", teacherId: "t_1", updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("periodStructures").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, workingDays: ["MON"], slotsByDay: { MON: [] },
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentAttendance").doc("att_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", dateKey: "2026-04-10", className: "5th", section: "A",
      entries: {}, updatedByUid: OWNER_UID, updatedByName: "Owner", createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolNotices").doc("notice_1").set({
      schoolId: SCHOOL_1, title: "Fee Notice", body: "Pay by 10th", createdByUid: OWNER_UID,
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolCertificates").doc("cert_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav",
      type: "BONAFIDE", certNo: "C-1", status: "ISSUED", issuedByUid: OWNER_UID,
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("cashBookSettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, expenseCategories: ["Bills"], incomeCategories: ["Misc"],
      adminApprovalLimit: 5000, updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("enquirySettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, sources: ["Walk-in"], whatsappTemplate: "Hello",
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("examSchedules").doc("exam_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", title: "Half Yearly", examType: "HALF_YEARLY",
      papers: [], updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("stockTransactions").doc("stx_1").set({
      schoolId: SCHOOL_1, itemId: "item_1", itemName: "Tie", txType: "STOCK_IN", qtyDelta: 10,
      reason: "Purchase", actorUid: OWNER_UID, actorName: "Owner", createdAt: ts,
    });
    await orgRef.collection("transportSettings").doc(SCHOOL_1).set({
      schoolId: SCHOOL_1, expenseCategories: ["Diesel"], updatedByUid: OWNER_UID,
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("staffSalaryProfiles").doc("sal_1").set({
      schoolId: SCHOOL_1, staffName: "Ramesh", basicSalary: 15000, active: true,
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("sessionTransitions").doc("trans_1").set({
      schoolId: SCHOOL_1, fromSession: "2025-2026", toSession: "2026-2027",
      actorUid: OWNER_UID, actorName: "Owner", createdAt: ts,
    });
    await orgRef.collection("classAssignments").doc("asgn_1").set({
      schoolId: SCHOOL_1, className: "5th", section: "A", subjectName: "MATH", teacherId: "t_1",
      updatedByUid: OWNER_UID, createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("classDiaryEntries").doc("diary_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", dateKey: "2026-04-10", className: "5th", section: "A",
      subjectName: "MATH", homework: "Ex 1", authorUid: OWNER_UID, authorName: "Owner",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("studentRemarks").doc("rem_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav",
      category: "Academic", text: "Good", authorUid: OWNER_UID, authorName: "Owner",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("gatePasses").doc("gate_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", dateKey: "2026-04-10", studentId: "stu_1",
      studentName: "Aarav", reason: "Doctor", issuedByUid: OWNER_UID, issuedByName: "Owner",
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("schoolCalendars").doc("cal_1").set({
      schoolId: SCHOOL_1, session: "2026-2027", holidays: [], updatedByUid: OWNER_UID,
      createdAt: ts, updatedAt: ts,
    });
    await orgRef.collection("savedRoles").doc("sr_1").set({
      name: "Fee Clerk",
      permissions: perms({ fees: "edit", cashBook: "view", students: "view" }),
      createdByUid: OWNER_UID,
      updatedByUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });
});

// -----------------------------------------------------------------------------
// 1. ALL 23 MODULES STRICTNESS MATRIX: none -> no read, view -> read only (no write),
//    and immediate revocation when permission is reduced from view -> none.
// -----------------------------------------------------------------------------
test("1. Strict per-module enforcement across all 23 modules (none=no read, view=no write, reduced=revoked immediately)", async () => {
  const orgPath = `organisations/${ORG_ID}`;
  const schPath = `${orgPath}/schools/${SCHOOL_1}`;
  const moduleDocs = [
    ["students", `${schPath}/students/stu_1`],
    ["marks", `${schPath}/marks/mark_1`],
    ["coScholastic", `${schPath}/coScholastic/co_1`],
    ["reports", `${schPath}/coScholastic/co_1`],
    ["timetable", `${orgPath}/timetableCells/cell_1`],
    ["teachers", `${orgPath}/periodStructures/${SCHOOL_1}`],
    ["attendance", `${orgPath}/studentAttendance/att_1`],
    ["fees", `${orgPath}/schoolNotices/notice_1`],
    ["studentRegister", `${schPath}/students/stu_1`],
    ["certificates", `${orgPath}/schoolCertificates/cert_1`],
    ["cashBook", `${orgPath}/cashBookSettings/${SCHOOL_1}`],
    ["enquiry", `${orgPath}/enquirySettings/${SCHOOL_1}`],
    ["exams", `${orgPath}/examSchedules/exam_1`],
    ["stock", `${orgPath}/stockTransactions/stx_1`],
    ["transport", `${orgPath}/transportSettings/${SCHOOL_1}`],
    ["salary", `${orgPath}/staffSalaryProfiles/sal_1`],
    ["sessionPromotion", `${orgPath}/sessionTransitions/trans_1`],
    ["resultAnalysis", `${orgPath}/classAssignments/asgn_1`],
    ["classDiary", `${orgPath}/classDiaryEntries/diary_1`],
    ["studentRemarks", `${orgPath}/studentRemarks/rem_1`],
    ["gate", `${orgPath}/gatePasses/gate_1`],
    ["settings", `${orgPath}/schoolCalendars/cal_1`],
    ["members", `${orgPath}/savedRoles/sr_1`],
  ];

  // Confirm all 23 modules are tested
  if (moduleDocs.length !== ALL_MODULES.length) {
    throw new Error(`Expected ${ALL_MODULES.length} modules, got ${moduleDocs.length}`);
  }

  const noAccessDb = testEnv.authenticatedContext(NO_ACCESS_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  for (const [mod, docPath] of moduleDocs) {
    // (a) Member with `none` CANNOT read
    await assertFails(noAccessDb.doc(docPath).get());

    // (b) Grant VIEW only to VIEWER_UID for this single module
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore()
        .collection("organisations").doc(ORG_ID)
        .collection("members").doc(VIEWER_UID)
        .set(memberDoc(VIEWER_UID, "OTHER", perms({ [mod]: "view" })));
    });

    // VIEW CAN read
    await assertSucceeds(viewerDb.doc(docPath).get());
    // VIEW CANNOT write (update or delete)
    await assertFails(viewerDb.doc(docPath).update({ updatedAt: pastTs(1000) }));
    await assertFails(viewerDb.doc(docPath).delete());

    // (c) Owner reduces VIEWER_UID permission from view -> none: access revoked IMMEDIATELY
    await assertSucceeds(
      ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc(VIEWER_UID).update({
        permissions: perms(),
        updatedAt: pastTs(500),
      })
    );
    await assertFails(viewerDb.doc(docPath).get());
  }
});

// -----------------------------------------------------------------------------
// 2. OUTSIDER & PENDING APPLICANT ISOLATION
// -----------------------------------------------------------------------------
test("2. Outsider and pending applicant can read NOTHING of the organisation", async () => {
  const applicantDb = testEnv.authenticatedContext(APPLICANT_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastTs(3000);

  // Applicant submits a valid pending join request (with phone & message)
  await assertSucceeds(
    applicantDb.collection("organisations").doc(ORG_ID).collection("joinRequests").doc(APPLICANT_UID).set({
      uid: APPLICANT_UID,
      name: "New Applicant",
      email: "applicant@school.test",
      phone: "9876543210",
      message: "I teach Class 5 Math",
      requestedRole: "OTHER",
      status: "pending",
      rejectionReason: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Applicant can read their OWN join request
  await assertSucceeds(
    applicantDb.collection("organisations").doc(ORG_ID).collection("joinRequests").doc(APPLICANT_UID).get()
  );

  const sensitivePaths = [
    `organisations/${ORG_ID}`,
    `organisations/${ORG_ID}/schools/${SCHOOL_1}`,
    `organisations/${ORG_ID}/schools/${SCHOOL_1}/students/stu_1`,
    `organisations/${ORG_ID}/schools/${SCHOOL_1}/marks/mark_1`,
    `organisations/${ORG_ID}/schoolNotices/notice_1`,
    `organisations/${ORG_ID}/cashBookSettings/${SCHOOL_1}`,
    `organisations/${ORG_ID}/members/${OWNER_UID}`,
    `organisations/${ORG_ID}/savedRoles/sr_1`,
    `organisations/${ORG_ID}/staffSalaryProfiles/sal_1`,
  ];

  for (const db of [applicantDb, outsiderDb]) {
    for (const p of sensitivePaths) {
      await assertFails(db.doc(p).get());
    }
    await assertFails(db.collection("organisations").doc(ORG_ID).collection("joinRequests").get());
    await assertFails(db.collection("organisations").doc(ORG_ID).collection("members").get());
  }
});

// -----------------------------------------------------------------------------
// 3. JOIN REQUEST LIFECYCLE (reject with reason, re-apply, cancel, abuse blocks)
// -----------------------------------------------------------------------------
test("3. Join request reject with reason, applicant re-apply clearing reason, cancel, and self-approve block", async () => {
  const applicantDb = testEnv.authenticatedContext(APPLICANT_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const ts = pastTs(4000);
  const reqPath = `organisations/${ORG_ID}/joinRequests/${APPLICANT_UID}`;

  // Applicant cannot create an already-approved join request or prefill rejectionReason
  await assertFails(
    applicantDb.doc(reqPath).set({
      uid: APPLICANT_UID, name: "Bad", email: "b@t.com", phone: "9876543210", message: "",
      requestedRole: "OTHER", status: "approved", createdAt: ts, updatedAt: ts,
    })
  );
  await assertFails(
    applicantDb.doc(reqPath).set({
      uid: APPLICANT_UID, name: "Bad", email: "b@t.com", phone: "9876543210", message: "",
      requestedRole: "OTHER", status: "pending", rejectionReason: "Fake", createdAt: ts, updatedAt: ts,
    })
  );

  // Valid submission
  await assertSucceeds(
    applicantDb.doc(reqPath).set({
      uid: APPLICANT_UID, name: "Aarti", email: "aarti@t.com", phone: "9876543210",
      message: "Fee desk", requestedRole: "OTHER", status: "pending", rejectionReason: "",
      createdAt: ts, updatedAt: ts,
    })
  );

  // Regular member without members:edit (Teacher) CANNOT reject or approve join requests
  await assertFails(
    teacherDb.doc(reqPath).update({ status: "rejected", reviewedByUid: TEACHER_UID, rejectionReason: "No", updatedAt: pastTs(2000) })
  );
  await assertFails(
    teacherDb.doc(reqPath).update({ status: "approved", reviewedByUid: TEACHER_UID, updatedAt: pastTs(2000) })
  );

  // Owner CAN reject with an optional short reason
  await assertSucceeds(
    ownerDb.doc(reqPath).update({
      status: "rejected",
      reviewedByUid: OWNER_UID,
      rejectionReason: "Please verify your mobile number with the office",
      updatedAt: pastTs(2000),
    })
  );

  // Applicant reads own rejected request & sees rejectionReason
  const snap = await assertSucceeds(applicantDb.doc(reqPath).get());
  if (snap.data().rejectionReason !== "Please verify your mobile number with the office") {
    throw new Error("Expected applicant to see rejectionReason");
  }

  // Applicant CANNOT self-approve on update
  await assertFails(
    applicantDb.doc(reqPath).update({ status: "approved", updatedAt: pastTs(1500) })
  );

  // Rejected applicant CAN re-apply cleanly (clearing rejectionReason & reviewedByUid)
  await assertSucceeds(
    applicantDb.doc(reqPath).update({
      name: "Aarti Sharma",
      phone: "9876543211",
      message: "Updated phone after talking to office",
      requestedRole: "OTHER",
      status: "pending",
      rejectionReason: "",
      reviewedByUid: "",
      updatedAt: pastTs(1000),
    })
  );

  // Applicant CAN cancel own pending request
  await assertSucceeds(applicantDb.doc(reqPath).delete());
});

// -----------------------------------------------------------------------------
// 4. NO ADMIN ROLE CREATION/PROMOTION (EVEN BY OWNER), CUSTOM ROLES ON MEMBERS, NO SELF-ESCALATION
// -----------------------------------------------------------------------------
test("4. ADMIN role creation/promotion is blocked for everyone (including Owner), customRoleName/savedRoleId on members, and zero self-escalation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const ts = pastTs(3000);

  // Neither legacy ADMIN nor OWNER can create a new ADMIN member or ADMIN invite code
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_new_admin").set(
      memberDoc("uid_new_admin", "ADMIN", allEditPerms(false))
    )
  );
  await assertFails(
    ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_new_admin").set(
      memberDoc("uid_new_admin", "ADMIN", allEditPerms(true))
    )
  );
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("inviteCodes").doc("INVADMIN").set({
      code: "INVADMIN", orgId: ORG_ID, orgName: "Sunrise Academy", presetRole: "ADMIN",
      allSchools: true, schools: [], permissions: allEditPerms(false), createdByUid: ADMIN_UID,
      expiresAt: Timestamp.fromMillis(Date.now() + 3600_000), usedByUid: "", createdAt: ts,
    })
  );
  await assertFails(
    ownerDb.collection("organisations").doc(ORG_ID).collection("inviteCodes").doc("INVADMIN").set({
      code: "INVADMIN", orgId: ORG_ID, orgName: "Sunrise Academy", presetRole: "ADMIN",
      allSchools: true, schools: [], permissions: allEditPerms(true), createdByUid: OWNER_UID,
      expiresAt: Timestamp.fromMillis(Date.now() + 3600_000), usedByUid: "", createdAt: ts,
    })
  );

  // Neither legacy ADMIN nor OWNER can promote an existing TEACHER to ADMIN
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      role: "ADMIN",
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      role: "ADMIN",
      updatedAt: pastTs(1000),
    })
  );

  // Member with members:edit CAN approve/create a custom role member (e.g. Fee Clerk with customRoleName & savedRoleId) without salary
  await assertSucceeds(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_fee_clerk").set(
      memberDoc("uid_fee_clerk", "OTHER", perms({ fees: "edit", cashBook: "view", students: "view" }), {
        customRoleName: "Fee Clerk",
        savedRoleId: "sr_1",
      })
    )
  );

  // Non-Owner CANNOT grant salary to a member
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_sal_bad").set(
      memberDoc("uid_sal_bad", "OTHER", perms({ salary: "view" }))
    )
  );

  // OWNER CAN create a custom role / OFFICE_OPERATOR member and grant salary
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_payroll_staff").set(
      memberDoc("uid_payroll_staff", "OTHER", allEditPerms(true), { customRoleName: "Payroll Clerk" })
    )
  );

  // OWNER CAN migrate a legacy ADMIN member to role OTHER named "Admin (old)" keeping permissions
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc(ADMIN_UID).update({
      role: "OTHER",
      customRoleName: "Admin (old)",
      updatedAt: pastTs(950),
    })
  );

  // Member CAN legally update own non-privilege profile fields (name, lastActiveAt)
  await assertSucceeds(
    teacherDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      name: "Teacher Updated",
      lastActiveAt: pastTs(900),
      updatedAt: pastTs(900),
    })
  );

  // Member CANNOT self-escalate own role, permissions, schools, customRoleName, or savedRoleId
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      permissions: allEditPerms(false),
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      role: "ADMIN",
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).update({
      customRoleName: "Super Admin",
      updatedAt: pastTs(1000),
    })
  );

  // Teacher CANNOT approve/create another member
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).collection("members").doc("uid_hack").set(
      memberDoc("uid_hack", "TEACHER", perms({ students: "view" }))
    )
  );
});

// -----------------------------------------------------------------------------
// 5. SAVED ROLES CRUD SECURITY & AUDIT LOG (OWNER-ONLY WRITE)
// -----------------------------------------------------------------------------
test("5. Saved Roles CRUD: OWNER-only create/update/delete, non-owners (including legacy ADMIN) denied writes, audit log works", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastTs(2000);

  // Legacy ADMIN (non-Owner) CANNOT create, update, or delete saved roles
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").set({
      name: "Exam Coordinator",
      permissions: perms({ exams: "edit", marks: "view", students: "view" }),
      createdByUid: ADMIN_UID,
      updatedByUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // OWNER can create & update saved roles (with or without salary)
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").set({
      name: "Exam Coordinator",
      permissions: perms({ exams: "edit", marks: "view", students: "view" }),
      createdByUid: OWNER_UID,
      updatedByUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").update({
      name: "Lead Exam Coordinator",
      permissions: perms({ exams: "edit", marks: "edit", students: "view" }),
      updatedByUid: OWNER_UID,
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").update({
      name: "Tampered",
      permissions: perms({ exams: "edit" }),
      updatedByUid: ADMIN_UID,
      updatedAt: pastTs(900),
    })
  );
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").delete()
  );

  // Owner CAN include salary permission in a saved role
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_sal_ok").set({
      name: "Payroll Lead",
      permissions: perms({ salary: "edit", cashBook: "view" }),
      createdByUid: OWNER_UID,
      updatedByUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Teacher (members: none) & outsider CANNOT read or write savedRoles
  await assertFails(teacherDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").get());
  await assertFails(outsiderDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").get());
  await assertFails(teacherDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").delete());

  // Owner can delete unused saved role & write savedRole auditLog
  await assertSucceeds(ownerDb.collection("organisations").doc(ORG_ID).collection("savedRoles").doc("sr_exam").delete());
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("auditLog").doc("log_sr_1").set({
      actorUid: OWNER_UID,
      actorName: "Owner",
      action: "SAVED_ROLE_DELETED",
      targetType: "savedRole",
      targetId: "sr_exam",
      summary: "Deleted saved role Exam Coordinator",
      createdAt: pastTs(500),
    })
  );
});

// -----------------------------------------------------------------------------
// 6. OWNER-ONLY MEMBER REMOVAL & IMMEDIATE REVOCATION UPON MEMBER REMOVAL
// -----------------------------------------------------------------------------
test("6. Only Owner can remove members (legacy ADMIN denied), Owner cannot be edited or removed, and removed member loses access immediately", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();

  // Legacy Admin CANNOT edit or delete Owner, and CANNOT delete Teacher
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc(OWNER_UID).update({
      role: "OTHER",
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc(OWNER_UID).delete()
  );
  await assertFails(
    adminDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).delete()
  );

  // Teacher currently CAN read students
  await assertSucceeds(
    teacherDb.collection("organisations").doc(ORG_ID).collection("schools").doc(SCHOOL_1).collection("students").doc("stu_1").get()
  );

  // Owner removes Teacher -> Teacher loses ALL access immediately
  await assertSucceeds(
    ownerDb.collection("organisations").doc(ORG_ID).collection("members").doc(TEACHER_UID).delete()
  );
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).collection("schools").doc(SCHOOL_1).collection("students").doc("stu_1").get()
  );
  await assertFails(
    teacherDb.collection("organisations").doc(ORG_ID).get()
  );
});
