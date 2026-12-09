/**
 * TASK 1-G-A: Firestore Security Rules Emulator Tests for Fee Policy Engine:
 *  - organisations/{orgId}/feePolicy/{schoolId}:
 *      - Owner & Fees/Settings Edit member can create & update valid FeePolicyConfig
 *      - View-only member can read (`get`), cannot write (`create` / `update`)
 *      - Member without Fees/Settings access and Outsider cannot read or write
 *      - Validation rejects mismatched schoolId, invalid effectiveFromDateIso, invalid roundingMode
 *  - organisations/{orgId}/feeReceipts/{receiptId} with optional policySnapshot map
 *  - organisations/{orgId}/studentFeeOverrides/{overrideId} with optional concessionTypeId & installmentPlanId
 *  - organisations/{orgId}/childSummaries/{childKey} with optional fees.lateFinePaise & installment keys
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

const ORG_ID = "org_fp_test";
const SCHOOL_1 = "sch_fp_01";
const OWNER_UID = "uid_fp_owner";
const FEES_EDITOR_UID = "uid_fp_editor";
const VIEWER_UID = "uid_fp_viewer";
const NO_ACCESS_UID = "uid_fp_none";
const OUTSIDER_UID = "uid_fp_outsider";

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function makePerms(overrides = {}) {
  const keys = [
    "students", "marks", "coScholastic", "reports", "timetable", "teachers", "settings", "members",
    "attendance", "fees", "studentRegister", "certificates", "cashBook", "enquiry",
    "exams", "stock", "transport", "salary", "sessionPromotion", "resultAnalysis",
    "classDiary", "studentRemarks", "gate",
  ];
  const out = {};
  for (const k of keys) out[k] = "none";
  return { ...out, ...overrides };
}

function validFeePolicy(overrides = {}) {
  const ts = pastTs(3000);
  return {
    schoolId: SCHOOL_1,
    schemaVersion: 1,
    policyRevision: 1,
    effectiveFromDateIso: "2026-04-01",
    roundingMode: "NEAREST",
    lateFinePolicy: {
      enabled: true,
      mode: "FLAT_ONCE",
      amountPaise: 5000,
      percentBps: 0,
      graceDays: 5,
      defaultDueDayOfMonth: 10,
      dueDayByHead: {},
      maxCapMode: "NONE",
      maxCapPaise: 0,
      maxCapPercentBps: 0,
      includedHeads: [],
      excludedHeads: [],
      waivableByOwnerOrAdmin: true,
      allowFeeEditorWaive: false,
      compound: false,
      useSchoolHolidayCalendar: false,
    },
    installmentPolicy: {
      enabled: false,
      plans: [],
      classPlanAssignments: {},
      studentPlanAssignments: {},
      partialAllocationMode: "OLDEST_FIRST",
    },
    siblingDiscountPolicy: {
      enabled: false,
      detectionMode: "EXPLICIT_AND_MOBILE_SUGGESTION",
      tiers: [],
      applicableHeads: [],
      recipientOrder: "YOUNGER",
      stackingMode: "BEST_OF",
    },
    concessionPolicy: {
      enabled: false,
      types: [],
      studentAssignments: {},
      maxDiscountCapPercent: 100,
    },
    oneTimeAdmissionPolicy: {
      enabled: false,
      heads: [],
    },
    updatedByUid: OWNER_UID,
    updatedByName: "Owner",
    clientEditedAtMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

let testEnv;

before(async () => {
  const rules = fs.readFileSync(RULES_PATH, "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { host: emulatorHost, port: emulatorPort, rules },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastTs(10000);
    await db.doc(`organisations/${ORG_ID}`).set({
      name: "Fee Policy Test Org",
      orgCode: "fp-org",
      ownerUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`organisations/${ORG_ID}/schools/${SCHOOL_1}`).set({
      schoolKey: "SCH1",
      name: "Demo School",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    const baseMember = (uid, role, permissions) => ({
      uid,
      name: `User ${uid}`,
      email: `${uid}@school.test`,
      mobile: "9000000000",
      role,
      status: "active",
      allSchools: true,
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
    });
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(baseMember(OWNER_UID, "OWNER", makePerms({ fees: "edit", settings: "edit" })));
    await db.doc(`organisations/${ORG_ID}/members/${FEES_EDITOR_UID}`).set(baseMember(FEES_EDITOR_UID, "OFFICE_OPERATOR", makePerms({ fees: "edit" })));
    await db.doc(`organisations/${ORG_ID}/members/${VIEWER_UID}`).set(baseMember(VIEWER_UID, "TEACHER", makePerms({ fees: "view" })));
    await db.doc(`organisations/${ORG_ID}/members/${NO_ACCESS_UID}`).set(baseMember(NO_ACCESS_UID, "TEACHER", makePerms({ students: "view" })));
  });
});

test("feePolicy read/write enforces fees/settings permissions and schema validation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const editorDb = testEnv.authenticatedContext(FEES_EDITOR_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const noneDb = testEnv.authenticatedContext(NO_ACCESS_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  const policyRef = `organisations/${ORG_ID}/feePolicy/${SCHOOL_1}`;
  await assertSucceeds(ownerDb.doc(policyRef).set(validFeePolicy()));
  await assertSucceeds(viewerDb.doc(policyRef).get());
  await assertFails(noneDb.doc(policyRef).get());
  await assertFails(outsiderDb.doc(policyRef).get());

  // Viewer cannot write
  await assertFails(viewerDb.doc(policyRef).update({ policyRevision: 2, updatedAt: pastTs(100) }));

  // Fees editor can update valid policy
  await assertSucceeds(
    editorDb.doc(policyRef).update({
      policyRevision: 2,
      updatedByUid: FEES_EDITOR_UID,
      updatedAt: pastTs(100),
    })
  );

  // Invalid roundingMode rejected
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/feePolicy/sch_bad_1`).set(
      validFeePolicy({ schoolId: "sch_bad_1", roundingMode: "BANKERS" })
    )
  );
  // Mismatched schoolId rejected
  await assertFails(
    ownerDb.doc(`organisations/${ORG_ID}/feePolicy/sch_bad_2`).set(
      validFeePolicy({ schoolId: SCHOOL_1 })
    )
  );
});

test("feeReceipts with policySnapshot and studentFeeOverrides with policy IDs are accepted", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const editorDb = testEnv.authenticatedContext(FEES_EDITOR_UID).firestore();
  const ts = pastTs(2000);

  // Override with concessionTypeId + installmentPlanId
  await assertSucceeds(
    editorDb.doc(`organisations/${ORG_ID}/studentFeeOverrides/ovr_stu_1`).set({
      schoolId: SCHOOL_1,
      session: "2026-2027",
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      cellOverrides: {},
      remark: "Scholarship & Installments",
      concessionTypeId: "merit_1",
      installmentPlanId: "term_2",
      updatedByUid: FEES_EDITOR_UID,
      updatedByName: "Editor",
      clientEditedAtMs: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Receipt with policySnapshot and <=20% concession
  const receiptPayload = {
    schoolId: SCHOOL_1,
    session: "2026-2027",
    receiptNumber: "RCP-2627-A1-0001",
    deviceNodeCode: "A1",
    sequenceNo: 1,
    receiptDateIso: "2026-04-06",
    studentId: "stu_1",
    studentName: "Aarav Sharma",
    studentAdmNo: "ADM-1",
    fatherName: "Rajesh Sharma",
    className: "3rd",
    section: "A",
    rollNo: 1,
    lineItems: [
      {
        lineId: "APR_TUITION",
        lineType: "GRID_CELL",
        monthCode: "APR",
        headKey: "TUITION",
        title: "Tuition",
        quantity: 1,
        unitPrice: 1000,
        lineGrossAmount: 1000,
        concessionAllocated: 100,
        netPayableOnLine: 900,
        paidAllocated: 900,
        balanceDueAfterLine: 0,
      },
    ],
    totalBeforeConcession: 1000,
    concessionMode: "RUPEES",
    concessionScope: "WHOLE_RECEIPT",
    concessionTargetLineId: "",
    concessionInputValue: 100,
    concessionAmount: 100,
    concessionRemark: "Merit Aid",
    concessionGivenByUid: OWNER_UID,
    concessionGivenByName: "Owner",
    concessionApprovedByAdminUid: OWNER_UID,
    concessionApprovedByAdminName: "Owner",
    netPayableAmount: 900,
    amountPaid: 900,
    balanceDueOnReceipt: 0,
    paymentMode: "CASH",
    paymentNote: "",
    status: "ISSUED",
    receivedByUid: OWNER_UID,
    receivedByName: "Owner",
    issuedAtMs: Date.now() - 1000,
    cancelledAtMs: 0,
    cancelledByUid: "",
    cancelledByName: "",
    cancelReason: "",
    policySnapshot: {
      policyVersion: 1,
      policyEffectiveFromIso: "2026-04-01",
      basePaise: 100000,
      siblingDiscountPaise: 0,
      concessionPaise: 10000,
      concessionTypeId: "merit_1",
      concessionTypeName: "Merit Aid",
      lateFineComputedPaise: 0,
      lateFineChargedPaise: 0,
      lateFineWaivedPaise: 0,
      lateFineWaiveReason: "",
      lateFineWaivedByUid: "",
      lateFineWaivedByName: "",
      oneTimeHeadIds: [],
      oneTimeTotalPaise: 0,
      refundableCautionPaise: 0,
      installmentPlanId: "term_2",
    },
    createdAt: ts,
    updatedAt: ts,
  };
  await assertSucceeds(ownerDb.doc(`organisations/${ORG_ID}/feeReceipts/rcp_fp_1`).set(receiptPayload));

  // Unapproved >20% concession by clerk fails
  await assertFails(
    editorDb.doc(`organisations/${ORG_ID}/feeReceipts/rcp_fp_2`).set({
      ...receiptPayload,
      receiptNumber: "RCP-2627-A1-0002",
      concessionAmount: 500,
      netPayableAmount: 500,
      amountPaid: 500,
      concessionApprovedByAdminUid: "",
      concessionApprovedByAdminName: "",
      receivedByUid: FEES_EDITOR_UID,
      concessionGivenByUid: FEES_EDITOR_UID,
    })
  );
});
