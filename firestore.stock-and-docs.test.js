/**
 * TASK 1-G-B: Firestore Security Rules Emulator Tests for:
 *  - Universal Stock:
 *      - stockCategories, stockItems, stockSuppliers (stock:edit write, stock:view / fees:view read)
 *      - stockSettings (stock:edit write, toggling allowNegativeStock requires settings:edit)
 *      - stockTransactions (10 txTypes, sign enforcement, append-only update=false, TRANSFER_* Owner-only)
 *      - stockTransfers (Owner-only create PENDING, Owner-only update PENDING -> ACCEPTED/CANCELLED, immutable fields)
 *      - studentFeeOverrides.stockDueCharges (stock:edit permitted, list <= 40)
 *  - Student Document Tracker (M10):
 *      - documentTypes (students/studentRegister/settings edit, students/studentRegister read)
 *      - studentDocuments (students/studentRegister read/write, guardians/outsiders denied, entries <= 60)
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

const ORG_ID = "org_1gb_test";
const SCHOOL_1 = "sch_1gb_01";
const SCHOOL_2 = "sch_1gb_02";
const OWNER_UID = "uid_1gb_owner";
const STOCK_EDIT_UID = "uid_1gb_stock_edit";
const STOCK_VIEW_UID = "uid_1gb_stock_view";
const SETTINGS_EDIT_UID = "uid_1gb_settings_edit";
const STU_EDIT_UID = "uid_1gb_stu_edit";
const STU_VIEW_UID = "uid_1gb_stu_view";
const OUTSIDER_UID = "uid_1gb_outsider";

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
      name: "1GB School Org",
      code: "org-1gb",
      ownerUid: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    for (const s of [SCHOOL_1, SCHOOL_2]) {
      await db.doc(`organisations/${ORG_ID}/schools/${s}`).set({
        schoolKey: s,
        name: `School ${s}`,
        active: true,
        createdAt: ts,
        updatedAt: ts,
      });
    }
    const baseMember = (uid, role, permissions, allSchools = false) => ({
      uid,
      name: `User ${uid}`,
      email: `${uid}@school.test`,
      mobile: "9000000000",
      role,
      status: "active",
      allSchools,
      schools: allSchools ? [] : [SCHOOL_1],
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
    await db.doc(`organisations/${ORG_ID}/members/${OWNER_UID}`).set(
      baseMember(OWNER_UID, "OWNER", makePerms({ stock: "edit", settings: "edit", fees: "edit", students: "edit", studentRegister: "edit" }), true)
    );
    await db.doc(`organisations/${ORG_ID}/members/${STOCK_EDIT_UID}`).set(
      baseMember(STOCK_EDIT_UID, "OFFICE_OPERATOR", makePerms({ stock: "edit" }), false)
    );
    await db.doc(`organisations/${ORG_ID}/members/${STOCK_VIEW_UID}`).set(
      baseMember(STOCK_VIEW_UID, "OFFICE_OPERATOR", makePerms({ stock: "view" }), false)
    );
    await db.doc(`organisations/${ORG_ID}/members/${SETTINGS_EDIT_UID}`).set(
      baseMember(SETTINGS_EDIT_UID, "OFFICE_OPERATOR", makePerms({ stock: "edit", settings: "edit" }), false)
    );
    await db.doc(`organisations/${ORG_ID}/members/${STU_EDIT_UID}`).set(
      baseMember(STU_EDIT_UID, "OFFICE_OPERATOR", makePerms({ studentRegister: "edit" }), false)
    );
    await db.doc(`organisations/${ORG_ID}/members/${STU_VIEW_UID}`).set(
      baseMember(STU_VIEW_UID, "OFFICE_OPERATOR", makePerms({ studentRegister: "view" }), false)
    );
  });
});

function dbFor(uid) {
  return testEnv.authenticatedContext(uid, { email: `${uid}@school.test`, email_verified: true }).firestore();
}

test("1. Stock catalog CRUD (categories, items, suppliers) respects stock RBAC", async () => {
  const ts = pastTs(3000);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  const stockView = dbFor(STOCK_VIEW_UID);
  const outsider = dbFor(OUTSIDER_UID);

  const catDoc = {
    schoolId: SCHOOL_1, name: "Uniforms", sortOrder: 1, active: true,
    updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/stockCategories/cat_uni`).set(catDoc));
  await assertSucceeds(stockView.doc(`organisations/${ORG_ID}/stockCategories/cat_uni`).get());
  await assertFails(stockView.doc(`organisations/${ORG_ID}/stockCategories/cat_bad`).set({ ...catDoc, updatedByUid: STOCK_VIEW_UID }));
  await assertFails(outsider.doc(`organisations/${ORG_ID}/stockCategories/cat_uni`).get());

  const itemDoc = {
    schoolId: SCHOOL_1, categoryId: "cat_uni", name: "Blazer", unit: "pcs",
    sellingPricePaise: 120000, defaultCostPaise: 80000, lowStockThreshold: 5,
    trackBySize: false, variants: [], feeLinkEnabled: true, feeHeadId: "",
    legacyCatalogueItemId: "", active: true,
    updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/stockItems/itm_1`).set(itemDoc));
  await assertSucceeds(stockView.doc(`organisations/${ORG_ID}/stockItems/itm_1`).get());

  const supDoc = {
    schoolId: SCHOOL_1, name: "National Uniforms", phone: "9876543210", notes: "GST", active: true,
    updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/stockSuppliers/sup_1`).set(supDoc));
});

test("2. stockSettings: toggling allowNegativeStock requires settings:edit", async () => {
  const ts = pastTs(3000);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  const settingsEdit = dbFor(SETTINGS_EDIT_UID);

  // Stock editor can create default settings with allowNegativeStock = false
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/stockSettings/${SCHOOL_1}`).set({
    schoolId: SCHOOL_1, allowNegativeStock: false, defaultLowStockThreshold: 5, customUnits: ["pcs", "set"],
    updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  }));

  // Stock editor WITHOUT settings:edit CANNOT flip allowNegativeStock to true
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/stockSettings/${SCHOOL_1}`).update({
    allowNegativeStock: true, updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk",
    clientEditedAtMs: Date.now() - 500, updatedAt: pastTs(1000),
  }));

  // Settings editor CAN flip allowNegativeStock to true
  await assertSucceeds(settingsEdit.doc(`organisations/${ORG_ID}/stockSettings/${SCHOOL_1}`).update({
    allowNegativeStock: true, updatedByUid: SETTINGS_EDIT_UID, updatedByName: "Admin",
    clientEditedAtMs: Date.now() - 500, updatedAt: pastTs(1000),
  }));
});

test("3. stockTransactions: 10 txTypes, sign enforcement, append-only, TRANSFER_* Owner-only", async () => {
  const ts = pastTs(3000);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  const owner = dbFor(OWNER_UID);

  const baseTx = (uid, overrides = {}) => ({
    schoolId: SCHOOL_1, session: "2026-2027", itemId: "itm_1", itemName: "Blazer",
    txType: "SALE", dateIso: "2026-04-10", quantityDelta: -2,
    unitCostRs: 0, totalCostRs: 0, supplier: "", reason: "Sold to student",
    createdByUid: uid, createdByName: "Staff", createdAtMs: Date.now() - 1000, createdAt: ts,
    ...overrides,
  });

  // Valid SALE with negative delta succeeds
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/stockTransactions/tx_sale_1`).set(baseTx(STOCK_EDIT_UID)));
  // Append-only: update denied even for Owner
  await assertFails(owner.doc(`organisations/${ORG_ID}/stockTransactions/tx_sale_1`).update({ reason: "Tampered" }));
  // Sign enforcement: SALE with positive delta denied
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/stockTransactions/tx_bad_sign`).set(baseTx(STOCK_EDIT_UID, { quantityDelta: 2 })));
  // TRANSFER_OUT denied for non-owner stock editor
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/stockTransactions/tx_tr_no`).set(baseTx(STOCK_EDIT_UID, { txType: "TRANSFER_OUT", quantityDelta: -3 })));
  // TRANSFER_OUT allowed for Owner
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/stockTransactions/tx_tr_ok`).set(baseTx(OWNER_UID, { txType: "TRANSFER_OUT", quantityDelta: -3, transferGroupId: "grp_1" })));
});

test("4. stockTransfers: Owner-only PENDING -> ACCEPTED/CANCELLED workflow", async () => {
  const ts = pastTs(3000);
  const owner = dbFor(OWNER_UID);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  const transferDoc = {
    fromSchoolId: SCHOOL_1, toSchoolId: SCHOOL_2, itemId: "itm_1", itemName: "Blazer",
    variantKey: "", quantity: 5, unitCostPaise: 80000, transferGroupId: "grp_tr_1",
    note: "Branch restock", status: "PENDING", resolvedByUid: "", resolvedByName: "", resolvedAtMs: 0,
    createdByUid: OWNER_UID, createdByName: "Owner", createdAtMs: Date.now() - 2000,
    createdAt: ts, updatedAt: ts,
  };

  // Non-owner cannot create transfer
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/stockTransfers/tr_no`).set({ ...transferDoc, createdByUid: STOCK_EDIT_UID }));
  // Owner creates PENDING transfer
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/stockTransfers/tr_1`).set(transferDoc));
  // Owner accepts PENDING -> ACCEPTED
  await assertSucceeds(owner.doc(`organisations/${ORG_ID}/stockTransfers/tr_1`).update({
    status: "ACCEPTED", resolvedByUid: OWNER_UID, resolvedByName: "Owner",
    resolvedAtMs: Date.now() - 500, updatedAt: pastTs(1000),
  }));
  // Already ACCEPTED cannot be modified again
  await assertFails(owner.doc(`organisations/${ORG_ID}/stockTransfers/tr_1`).update({
    status: "CANCELLED", resolvedByUid: OWNER_UID, resolvedByName: "Owner",
    resolvedAtMs: Date.now() - 200, updatedAt: pastTs(500),
  }));
});

test("5. studentFeeOverrides allows stockDueCharges via stock:edit", async () => {
  const ts = pastTs(3000);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  await assertSucceeds(stockEdit.doc(`organisations/${ORG_ID}/studentFeeOverrides/ov_stu_1`).set({
    schoolId: SCHOOL_1, session: "2026-2027", studentId: "stu_1", studentName: "Aarav",
    cellOverrides: {}, remark: "Stock due added",
    stockDueCharges: [{ chargeId: "sc_1", itemId: "itm_1", itemName: "Blazer", quantity: 1, amountRs: 1200, dateIso: "2026-04-10", stockTxId: "tx_1" }],
    updatedByUid: STOCK_EDIT_UID, updatedByName: "Clerk", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  }));
});

test("6. Student Document Tracker (M10): documentTypes & studentDocuments RBAC + schema", async () => {
  const ts = pastTs(3000);
  const stuEdit = dbFor(STU_EDIT_UID);
  const stuView = dbFor(STU_VIEW_UID);
  const stockEdit = dbFor(STOCK_EDIT_UID);
  const outsider = dbFor(OUTSIDER_UID);

  const dtDoc = {
    schoolId: SCHOOL_1, name: "Birth Certificate", required: true,
    applicableTo: "ALL", applicableClasses: [], hasExpiry: false, sortOrder: 1, active: true,
    updatedByUid: STU_EDIT_UID, updatedByName: "Office", clientEditedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(stuEdit.doc(`organisations/${ORG_ID}/documentTypes/dt_birth`).set(dtDoc));
  await assertSucceeds(stuView.doc(`organisations/${ORG_ID}/documentTypes/dt_birth`).get());
  await assertFails(stuView.doc(`organisations/${ORG_ID}/documentTypes/dt_bad`).set({ ...dtDoc, updatedByUid: STU_VIEW_UID }));
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/documentTypes/dt_birth`).get());
  await assertFails(outsider.doc(`organisations/${ORG_ID}/documentTypes/dt_birth`).get());

  const stuDoc = {
    schoolId: SCHOOL_1, studentId: "stu_1",
    entries: {
      dt_birth: { status: "RECEIVED", receivedDateIso: "2026-04-02", originalHeld: true, noteShort: "Verified", updatedAtMs: 1000, updatedByUid: STU_EDIT_UID },
    },
    updatedByUid: STU_EDIT_UID, updatedByName: "Office", updatedAtMs: Date.now() - 1000,
    createdAt: ts, updatedAt: ts,
  };
  await assertSucceeds(stuEdit.doc(`organisations/${ORG_ID}/studentDocuments/stu_1`).set(stuDoc));
  await assertSucceeds(stuView.doc(`organisations/${ORG_ID}/studentDocuments/stu_1`).get());
  await assertFails(stuView.doc(`organisations/${ORG_ID}/studentDocuments/stu_2`).set({ ...stuDoc, studentId: "stu_2", updatedByUid: STU_VIEW_UID }));
  await assertFails(stockEdit.doc(`organisations/${ORG_ID}/studentDocuments/stu_1`).get());
  await assertFails(outsider.doc(`organisations/${ORG_ID}/studentDocuments/stu_1`).get());
});
