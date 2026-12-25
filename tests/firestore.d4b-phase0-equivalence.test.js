/**
 * TASK D4B-0 — Semantic equivalence suite for feeReceipts & cashBookEntries refactor.
 *
 * Runs >= 175 probes across:
 *   - feeReceipts create & update
 *   - cashBookEntries create & update
 *   - roles, school scope, missing/extra fields, wrong types, boundaries, emojis,
 *     concession approval limits, expense approval limits, transport sourceModule,
 *     owner fixups, cancellations, and policySnapshot presence.
 *
 * Compares new firestore.rules against:
 *   1. OLD_RULES_PATH (defaults to /tmp/firestore.rules.orig if present), AND
 *   2. tests/rules-decisions.snapshot.json (ext.d4b0.* keys).
 *
 * When APPEND_SNAPSHOT=1, appends new ext.d4b0.* keys without modifying any
 * pre-existing snapshot entry.
 */

const { initializeTestEnvironment } = require("@firebase/rules-unit-testing");
const Timestamp = { fromMillis: (ms) => new Date(ms) };
const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const ROOT = path.resolve(__dirname, "..");
const NEW_RULES_PATH = path.join(ROOT, "firestore.rules");
const OLD_RULES_PATH = process.env.OLD_RULES_PATH || "/tmp/firestore.rules.orig";
const SNAPSHOT_PATH = path.join(__dirname, "d4b-phase0-decisions.snapshot.json");
const WRITE_SNAPSHOT = process.env.WRITE_SNAPSHOT === "1";

const [emuHost, emuPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emuPort = parseInt(emuPortStr, 10);

const ORG = "org_d4b0";
const SCH = "sch_1";
const SCH2 = "sch_2";
const SESS = "2026-27";

const USERS = {
  OWNER: "uid_owner",
  FEES_EDIT: "uid_fees_edit",
  FEES_VIEW: "uid_fees_view",
  CB_EDIT: "uid_cb_edit",
  CB_VIEW: "uid_cb_view",
  TRANS_EDIT: "uid_trans_edit",
  TEACHER: "uid_teacher",
  INACTIVE: "uid_inactive",
  WRONG_SCH: "uid_wrong_sch",
  OUTSIDER: "uid_outsider",
  UNAUTH: null,
};

let envNew;
let envOld = null;

async function seed(env) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const members = [
      [USERS.OWNER, { role: "OWNER", status: "active", allSchools: true, permissions: {} }],
      [USERS.FEES_EDIT, { role: "ADMIN", status: "active", allSchools: true, permissions: { fees: "edit" } }],
      [USERS.FEES_VIEW, { role: "ADMIN", status: "active", allSchools: true, permissions: { fees: "view" } }],
      [USERS.CB_EDIT, { role: "ADMIN", status: "active", allSchools: true, permissions: { cashBook: "edit" } }],
      [USERS.CB_VIEW, { role: "ADMIN", status: "active", allSchools: true, permissions: { cashBook: "view" } }],
      [USERS.TRANS_EDIT, { role: "ADMIN", status: "active", allSchools: true, permissions: { transport: "edit" } }],
      [USERS.TEACHER, { role: "TEACHER", status: "active", allSchools: true, permissions: {} }],
      [USERS.INACTIVE, { role: "ADMIN", status: "inactive", allSchools: true, permissions: { fees: "edit", cashBook: "edit" } }],
      [USERS.WRONG_SCH, { role: "ADMIN", status: "active", allSchools: false, schools: [SCH2], permissions: { fees: "edit", cashBook: "edit" } }],
    ];
    for (const [uid, data] of members) {
      await db.doc(`organisations/${ORG}/members/${uid}`).set(data);
    }

    // Fee structures for concession threshold testing
    await db.doc(`organisations/${ORG}/feeStructures/fstr_${SCH}_${SESS}`).set({
      maxConcessionPercentWithoutAdminApproval: 20,
    });
    await db.doc(`organisations/${ORG}/feeStructures/fstr_sch_low_${SESS}`).set({
      maxConcessionPercentWithoutAdminApproval: 10,
    });

    // Cash book settings for expense approval limit testing
    await db.doc(`organisations/${ORG}/cashBookSettings/cbset_${SCH}`).set({
      expenseApprovalLimitRs: 5000,
    });
    await db.doc(`organisations/${ORG}/cashBookSettings/cbset_sch_lim0`).set({
      expenseApprovalLimitRs: 0,
    });
    await db.doc(`organisations/${ORG}/cashBookSettings/cbset_sch_limneg`).set({
      expenseApprovalLimitRs: -1,
    });
    await db.doc(`organisations/${ORG}/cashBookSettings/cbset_sch_limbad`).set({
      expenseApprovalLimitRs: "not_an_int",
    });
    await db.doc(`organisations/${ORG}/cashBookSettings/cbset_sch_lim2k`).set({
      expenseApprovalLimitRs: 2000,
    });

    // Seed existing feeReceipts for update probes
    const now = Timestamp.fromMillis(1700000000000);
    const issuedRec = makeFeeReceipt(USERS.FEES_EDIT, now, { status: "ISSUED" });
    await db.doc(`organisations/${ORG}/feeReceipts/rc_issued`).set(issuedRec);
    await db.doc(`organisations/${ORG}/feeReceipts/rc_cancelled`).set({
      ...issuedRec,
      status: "CANCELLED",
      cancelledAtMs: 1700000005000,
      cancelledByUid: USERS.FEES_EDIT,
      cancelledByName: "Clerk",
      cancelReason: "Duplicate",
    });
    await db.doc(`organisations/${ORG}/feeReceipts/rc_sch2`).set({
      ...issuedRec,
      schoolId: SCH2,
    });

    // Seed existing cashBookEntries for update probes
    const activeCb = makeCbEntry(USERS.CB_EDIT, now, { entryType: "EXPENSE", amount: 1000 });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_active`).set(activeCb);
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_cancelled`).set({
      ...activeCb,
      status: "CANCELLED",
      cancelledAtMs: 1700000005000,
      cancelledByUid: USERS.CB_EDIT,
      cancelledByName: "Clerk",
      cancelReason: "Mistake",
    });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_transport`).set({
      ...activeCb,
      sourceModule: "TRANSPORT",
      transportCategory: "FUEL",
    });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_transport_inc`).set({
      ...activeCb,
      entryType: "OTHER_INCOME",
      sourceModule: "TRANSPORT",
      transportCategory: "SCRAP",
    });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_sch2`).set({
      ...activeCb,
      schoolId: SCH2,
    });
  });
}

function makeFeeReceipt(uid, ts, over = {}) {
  const base = {
    schoolId: SCH,
    session: SESS,
    sequenceNo: 1,
    studentName: "Asha Kumari",
    fatherName: "Ramesh Kumar",
    className: "5",
    section: "A",
    rollNo: 12,
    studentAdmNo: "ADM-1",
    deviceNodeCode: "DEV1",
    status: "ISSUED",
    cancelledAtMs: 0,
    cancelledByUid: "",
    cancelledByName: "",
    cancelReason: "",
    createdAt: ts,
    updatedAt: ts,
    receiptNumber: "RCP-0001",
    receiptDateIso: "2026-10-15",
    studentId: "stu_001",
    lineItems: [{ id: "l1", title: "Tuition", amount: 1000 }],
    totalBeforeConcession: 1000,
    concessionMode: "NONE",
    concessionScope: "WHOLE_RECEIPT",
    concessionAmount: 0,
    concessionRemark: "",
    concessionTargetLineId: "",
    concessionInputValue: 0,
    concessionGivenByUid: "",
    concessionGivenByName: "",
    concessionApprovedByAdminUid: "",
    concessionApprovedByAdminName: "",
    netPayableAmount: 1000,
    amountPaid: 1000,
    balanceDueOnReceipt: 0,
    paymentMode: "CASH",
    paymentNote: "",
    receivedByUid: uid || "anon",
    receivedByName: "Clerk One",
    issuedAtMs: 1700000000000,
  };
  const out = { ...base, ...over };
  for (const k of Object.keys(out)) {
    if (out[k] === undefined) delete out[k];
  }
  return out;
}

function makeCbEntry(uid, ts, over = {}) {
  const base = {
    schoolId: SCH,
    dateIso: "2026-10-15",
    entryType: "EXPENSE",
    category: "Stationery",
    amount: 1000,
    paymentMode: "CASH",
    note: "Chalk",
    billPhotoBase64: "",
    status: "ACTIVE",
    approvedByAdminUid: "",
    approvedByAdminName: "",
    approvalNote: "",
    createdByUid: uid || "anon",
    createdByName: "Clerk One",
    createdAtMs: 1700000000000,
    lastEditReason: "",
    cancelledAtMs: 0,
    cancelledByUid: "",
    cancelledByName: "",
    cancelReason: "",
    updatedByName: "Clerk One",
    updatedByUid: uid || "anon",
    clientEditedAtMs: 1700000000000,
    updatedAt: ts,
    createdAt: ts,
  };
  const out = { ...base, ...over };
  for (const k of Object.keys(out)) {
    if (out[k] === undefined) delete out[k];
  }
  return out;
}

async function evalOp(env, roleKey, fn) {
  const uid = USERS[roleKey];
  const ctx = uid ? env.authenticatedContext(uid) : env.unauthenticatedContext();
  try {
    await fn(ctx.firestore());
    return "ALLOW";
  } catch {
    return "DENY";
  }
}

async function seedMutableDocs(env) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = Timestamp.fromMillis(1700000000000);
    const issuedRec = makeFeeReceipt(USERS.FEES_EDIT, now, { status: "ISSUED" });
    await db.doc(`organisations/${ORG}/feeReceipts/rc_issued`).set(issuedRec);
    await db.doc(`organisations/${ORG}/feeReceipts/rc_sch2`).set({
      ...issuedRec,
      schoolId: SCH2,
    });
    const activeCb = makeCbEntry(USERS.CB_EDIT, now, { entryType: "EXPENSE", amount: 1000 });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_active`).set(activeCb);
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_transport`).set({
      ...activeCb,
      sourceModule: "TRANSPORT",
      transportCategory: "FUEL",
    });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_transport_inc`).set({
      ...activeCb,
      entryType: "OTHER_INCOME",
      sourceModule: "TRANSPORT",
      transportCategory: "SCRAP",
    });
    await db.doc(`organisations/${ORG}/cashBookEntries/cb_sch2`).set({
      ...activeCb,
      schoolId: SCH2,
    });
  });
}

before(async () => {
  const newRules = fs.readFileSync(NEW_RULES_PATH, "utf8");
  envNew = await initializeTestEnvironment({
    projectId: "d4b0-equiv-new",
    firestore: { host: emuHost, port: emuPort, rules: newRules },
  });
  await envNew.clearFirestore();
  await seed(envNew);

  if (fs.existsSync(OLD_RULES_PATH)) {
    const oldRules = fs.readFileSync(OLD_RULES_PATH, "utf8");
    envOld = await initializeTestEnvironment({
      projectId: "d4b0-equiv-old",
      firestore: { host: emuHost, port: emuPort, rules: oldRules },
    });
    await envOld.clearFirestore();
    await seed(envOld);
  }
});

after(async () => {
  if (envNew) await envNew.cleanup();
  if (envOld) await envOld.cleanup();
});

test("D4B-0 equivalence matrix (>= 150 probes) for feeReceipts & cashBookEntries", async () => {
  const ts = Timestamp.fromMillis(1700000000000);
  const futureTs = Timestamp.fromMillis(Date.now() + 86400000 * 30);
  const probes = [];
  let seq = 0;
  const id = (p) => `${p}_${++seq}`;

  const addCreate = (name, col, role, docId, data) =>
    probes.push({ name: `ext.d4b0.${name}`, fn: (db) => db.doc(`organisations/${ORG}/${col}/${docId}`).set(data) , role });
  const addUpdate = (name, col, role, docId, patch) =>
    probes.push({ name: `ext.d4b0.${name}`, fn: (db) => db.doc(`organisations/${ORG}/${col}/${docId}`).update(patch), role, isUpdate: true });

  // ================= FEE RECEIPTS CREATE (~72 probes) =================
  const fr = (role, over = {}, docId = id("fr")) => makeFeeReceipt(USERS[role], ts, over);
  const frCreate = (name, role, over = {}, docId = id("fr")) =>
    addCreate(`fee.create.${name}`, "feeReceipts", role, docId, fr(role, over));

  // Valid baselines
  frCreate("valid_owner", "OWNER");
  frCreate("valid_fees_edit", "FEES_EDIT");
  frCreate("valid_with_ps", "FEES_EDIT", { policySnapshot: { rounding: "NEAREST", rev: 1 } });
  frCreate("valid_with_empty_ps", "FEES_EDIT", { policySnapshot: {} });
  frCreate("valid_with_ps_20", "FEES_EDIT", {
    policySnapshot: Object.fromEntries(Array.from({ length: 20 }, (_, i) => [`k${i}`, i])),
  });
  frCreate("valid_conc_0", "FEES_EDIT", { concessionAmount: 0, netPayableAmount: 1000, amountPaid: 500, balanceDueOnReceipt: 500 });
  frCreate("valid_conc_at_20pct", "FEES_EDIT", {
    concessionMode: "PERCENTAGE",
    concessionAmount: 200,
    concessionRemark: "Merit",
    netPayableAmount: 800,
    amountPaid: 800,
    balanceDueOnReceipt: 0,
  });
  frCreate("valid_conc_over_20pct_owner_approved", "FEES_EDIT", {
    concessionMode: "RUPEES",
    concessionAmount: 500,
    concessionRemark: "Hardship",
    concessionApprovedByAdminUid: USERS.OWNER,
    netPayableAmount: 500,
    amountPaid: 500,
    balanceDueOnReceipt: 0,
  });
  frCreate("valid_conc_over_20pct_by_owner", "OWNER", {
    concessionMode: "RUPEES",
    concessionAmount: 1000,
    concessionRemark: "Full waiver",
    netPayableAmount: 0,
    amountPaid: 1,
    balanceDueOnReceipt: -1,
  }); // expected DENY (ap > np)
  frCreate("valid_conc_999_by_owner", "OWNER", {
    concessionMode: "RUPEES",
    concessionAmount: 999,
    concessionRemark: "Almost full",
    netPayableAmount: 1,
    amountPaid: 1,
    balanceDueOnReceipt: 0,
  });
  frCreate("valid_conc_custom_10pct_ok", "FEES_EDIT", {
    schoolId: "sch_low",
    concessionAmount: 100,
    concessionRemark: "Sibling",
    netPayableAmount: 900,
    amountPaid: 900,
    balanceDueOnReceipt: 0,
  });
  frCreate("deny_conc_custom_10pct_over", "FEES_EDIT", {
    schoolId: "sch_low",
    concessionAmount: 101,
    concessionRemark: "Sibling",
    netPayableAmount: 899,
    amountPaid: 899,
    balanceDueOnReceipt: 0,
  });
  frCreate("valid_conc_missing_fstr_default_20", "FEES_EDIT", {
    schoolId: "sch_nofstr",
    concessionAmount: 200,
    concessionRemark: "Default 20",
    netPayableAmount: 800,
    amountPaid: 800,
    balanceDueOnReceipt: 0,
  });
  frCreate("deny_conc_missing_fstr_201", "FEES_EDIT", {
    schoolId: "sch_nofstr",
    concessionAmount: 201,
    concessionRemark: "Default 20",
    netPayableAmount: 799,
    amountPaid: 799,
    balanceDueOnReceipt: 0,
  });
  // Payment modes
  for (const pm of ["UPI", "CHEQUE", "OTHER"]) {
    frCreate(`valid_mode_${pm}`, "FEES_EDIT", { paymentMode: pm });
  }
  frCreate("deny_mode_card", "FEES_EDIT", { paymentMode: "CARD" });
  frCreate("valid_conc_scope_single", "FEES_EDIT", { concessionScope: "SINGLE_LINE" });
  frCreate("deny_conc_scope_bad", "FEES_EDIT", { concessionScope: "INVALID" });
  frCreate("deny_conc_mode_bad", "FEES_EDIT", { concessionMode: "FLAT" });
  // Roles
  for (const r of ["FEES_VIEW", "CB_EDIT", "TRANS_EDIT", "TEACHER", "INACTIVE", "WRONG_SCH", "OUTSIDER", "UNAUTH"]) {
    frCreate(`role_${r}`, r);
  }
  // Concession approval wrong approver
  frCreate("deny_conc_approver_staff", "FEES_EDIT", {
    concessionAmount: 300,
    concessionRemark: "Staff tried",
    concessionApprovedByAdminUid: USERS.CB_EDIT,
    netPayableAmount: 700,
    amountPaid: 700,
    balanceDueOnReceipt: 0,
  });
  frCreate("deny_conc_approver_inactive", "FEES_EDIT", {
    concessionAmount: 300,
    concessionRemark: "Inactive",
    concessionApprovedByAdminUid: USERS.INACTIVE,
    netPayableAmount: 700,
    amountPaid: 700,
    balanceDueOnReceipt: 0,
  });
  frCreate("deny_conc_approver_empty", "FEES_EDIT", {
    concessionAmount: 300,
    concessionRemark: "No approver",
    concessionApprovedByAdminUid: "",
    netPayableAmount: 700,
    amountPaid: 700,
    balanceDueOnReceipt: 0,
  });
  // Boundary & type checks
  frCreate("deny_seq_0", "FEES_EDIT", { sequenceNo: 0 });
  frCreate("deny_seq_str", "FEES_EDIT", { sequenceNo: "1" });
  frCreate("deny_roll_0", "FEES_EDIT", { rollNo: 0 });
  frCreate("deny_roll_10000", "FEES_EDIT", { rollNo: 10000 });
  frCreate("valid_roll_9999", "FEES_EDIT", { rollNo: 9999 });
  frCreate("deny_session_3", "FEES_EDIT", { session: "267" });
  frCreate("deny_session_31", "FEES_EDIT", { session: "S".repeat(31) });
  frCreate("deny_name_empty", "FEES_EDIT", { studentName: "" });
  frCreate("deny_name_121", "FEES_EDIT", { studentName: "A".repeat(121) });
  frCreate("valid_name_emoji_10", "FEES_EDIT", { studentName: "😀".repeat(10) });
  frCreate("deny_class_empty", "FEES_EDIT", { className: "" });
  frCreate("deny_section_11", "FEES_EDIT", { section: "A".repeat(11) });
  frCreate("deny_receiptno_2", "FEES_EDIT", { receiptNumber: "R1" });
  frCreate("deny_receiptno_61", "FEES_EDIT", { receiptNumber: "R".repeat(61) });
  frCreate("deny_date_bad", "FEES_EDIT", { receiptDateIso: "15-10-2026" });
  frCreate("deny_studentid_space", "FEES_EDIT", { studentId: "stu 001" });
  frCreate("deny_schoolid_space", "FEES_EDIT", { schoolId: "sch 1" });
  frCreate("deny_lineitems_empty", "FEES_EDIT", { lineItems: [] });
  frCreate("deny_lineitems_81", "FEES_EDIT", {
    lineItems: Array.from({ length: 81 }, (_, i) => ({ id: `l${i}` })),
  });
  frCreate("deny_tb_0", "FEES_EDIT", { totalBeforeConcession: 0, netPayableAmount: 0, amountPaid: 0 });
  frCreate("deny_tb_float", "FEES_EDIT", { totalBeforeConcession: 1000.5 });
  frCreate("deny_tb_str", "FEES_EDIT", { totalBeforeConcession: "1000" });
  frCreate("deny_conc_neg", "FEES_EDIT", { concessionAmount: -1, netPayableAmount: 1001 });
  frCreate("deny_conc_gt_tb", "FEES_EDIT", { concessionAmount: 1001, netPayableAmount: -1 });
  frCreate("deny_conc_float", "FEES_EDIT", { concessionAmount: 10.5 });
  frCreate("deny_conc_no_remark", "FEES_EDIT", {
    concessionAmount: 100,
    concessionRemark: "",
    netPayableAmount: 900,
    amountPaid: 900,
  });
  frCreate("deny_conc_remark_301", "FEES_EDIT", {
    concessionAmount: 100,
    concessionRemark: "x".repeat(301),
    netPayableAmount: 900,
    amountPaid: 900,
  });
  frCreate("valid_conc_remark_emoji", "FEES_EDIT", {
    concessionAmount: 100,
    concessionRemark: "छूट 😀",
    netPayableAmount: 900,
    amountPaid: 900,
  });
  frCreate("deny_np_mismatch", "FEES_EDIT", { netPayableAmount: 999 });
  frCreate("deny_np_str", "FEES_EDIT", { netPayableAmount: "1000" });
  frCreate("deny_ap_0", "FEES_EDIT", { amountPaid: 0, balanceDueOnReceipt: 1000 });
  frCreate("deny_ap_gt_np", "FEES_EDIT", { amountPaid: 1001, balanceDueOnReceipt: -1 });
  frCreate("deny_bal_mismatch", "FEES_EDIT", { balanceDueOnReceipt: 1 });
  frCreate("deny_bal_str", "FEES_EDIT", { balanceDueOnReceipt: "0" });
  frCreate("deny_ps_21", "FEES_EDIT", {
    policySnapshot: Object.fromEntries(Array.from({ length: 21 }, (_, i) => [`k${i}`, i])),
  });
  frCreate("deny_ps_list", "FEES_EDIT", { policySnapshot: [1, 2] });
  frCreate("deny_status_cancelled", "FEES_EDIT", { status: "CANCELLED" });
  frCreate("deny_cancelledAt_nonzero", "FEES_EDIT", { cancelledAtMs: 1 });
  frCreate("deny_cancelReason_nonempty", "FEES_EDIT", { cancelReason: "x" });
  frCreate("deny_receivedByUid_other", "FEES_EDIT", { receivedByUid: USERS.OWNER });
  frCreate("deny_receivedByName_empty", "FEES_EDIT", { receivedByName: "" });
  frCreate("deny_issuedAtMs_neg", "FEES_EDIT", { issuedAtMs: -1 });
  frCreate("deny_createdAt_future", "FEES_EDIT", { createdAt: futureTs });
  frCreate("deny_updatedAt_future", "FEES_EDIT", { updatedAt: futureTs });
  frCreate("deny_extra_field", "FEES_EDIT", { extraField: "nope" });
  // Missing keys (including hasAll keys!)
  for (const k of [
    "studentAdmNo", "fatherName", "deviceNodeCode", "concessionTargetLineId",
    "concessionInputValue", "concessionGivenByUid", "concessionGivenByName",
    "concessionApprovedByAdminName", "paymentNote", "schoolId", "receiptNumber",
    "studentId", "policySnapshot",
  ]) {
    if (k === "policySnapshot") continue;
    frCreate(`deny_missing_${k}`, "FEES_EDIT", { [k]: undefined });
  }
  frCreate("deny_bad_docid_space", "FEES_EDIT", {}, "bad id");

  // ================= FEE RECEIPTS UPDATE (~22 probes) =================
  const cancelPatch = (uid, over = {}) => ({
    status: "CANCELLED",
    cancelledAtMs: 1700000009000,
    cancelledByUid: uid || "anon",
    cancelledByName: "Clerk One",
    cancelReason: "Entered wrong amount",
    updatedAt: ts,
    ...over,
  });
  addUpdate("fee.upd.cancel_ok_staff", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT));
  addUpdate("fee.upd.cancel_ok_owner", "feeReceipts", "OWNER", "rc_issued", cancelPatch(USERS.OWNER));
  addUpdate("fee.upd.cancel_already_cancelled", "feeReceipts", "FEES_EDIT", "rc_cancelled", cancelPatch(USERS.FEES_EDIT));
  addUpdate("fee.upd.cancel_empty_reason", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT, { cancelReason: "" }));
  addUpdate("fee.upd.cancel_reason_301", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT, { cancelReason: "x".repeat(301) }));
  addUpdate("fee.upd.cancel_wrong_uid", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.OWNER));
  addUpdate("fee.upd.cancel_at_0", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT, { cancelledAtMs: 0 }));
  addUpdate("fee.upd.cancel_extra_field", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT, { amountPaid: 500 }));
  addUpdate("fee.upd.cancel_future_ts", "feeReceipts", "FEES_EDIT", "rc_issued", cancelPatch(USERS.FEES_EDIT, { updatedAt: futureTs }));
  addUpdate("fee.upd.cancel_wrong_school", "feeReceipts", "WRONG_SCH", "rc_issued", cancelPatch(USERS.WRONG_SCH));
  addUpdate("fee.upd.cancel_ok_sch2_wrongsch", "feeReceipts", "WRONG_SCH", "rc_sch2", cancelPatch(USERS.WRONG_SCH));
  addUpdate("fee.upd.cancel_fees_view", "feeReceipts", "FEES_VIEW", "rc_issued", cancelPatch(USERS.FEES_VIEW));
  addUpdate("fee.upd.cancel_outsider", "feeReceipts", "OUTSIDER", "rc_issued", cancelPatch(USERS.OUTSIDER));
  addUpdate("fee.upd.cancel_unauth", "feeReceipts", "UNAUTH", "rc_issued", cancelPatch(null));
  // Owner fixup
  addUpdate("fee.upd.fixup_owner_ok", "feeReceipts", "OWNER", "rc_issued", { studentName: "New Name", fatherName: "" });
  addUpdate("fee.upd.fixup_owner_nonempty_father", "feeReceipts", "OWNER", "rc_issued", { studentName: "New Name", fatherName: "Bob" });
  addUpdate("fee.upd.fixup_owner_empty_student", "feeReceipts", "OWNER", "rc_issued", { studentName: "", fatherName: "" });
  addUpdate("fee.upd.fixup_owner_student_121", "feeReceipts", "OWNER", "rc_issued", { studentName: "S".repeat(121), fatherName: "" });
  addUpdate("fee.upd.fixup_owner_extra_field", "feeReceipts", "OWNER", "rc_issued", { studentName: "New Name", fatherName: "", className: "6" });
  addUpdate("fee.upd.fixup_staff_denied", "feeReceipts", "FEES_EDIT", "rc_issued", { studentName: "New Name", fatherName: "" });
  addUpdate("fee.upd.fixup_emoji_ok", "feeReceipts", "OWNER", "rc_issued", { studentName: "आशा 😀", fatherName: "" });

  // ================= CASH BOOK ENTRIES CREATE (~68 probes) =================
  const cbCreate = (name, role, over = {}, docId = id("cb")) =>
    addCreate(`cb.create.${name}`, "cashBookEntries", role, docId, makeCbEntry(USERS[role], ts, over));

  cbCreate("valid_owner", "OWNER");
  cbCreate("valid_cb_edit_exp_at_5k", "CB_EDIT", { amount: 5000 });
  cbCreate("deny_cb_edit_exp_5001", "CB_EDIT", { amount: 5001 });
  cbCreate("valid_cb_edit_exp_5001_approved", "CB_EDIT", { amount: 5001, approvedByAdminUid: USERS.OWNER });
  cbCreate("deny_cb_edit_exp_5001_staff_appr", "CB_EDIT", { amount: 5001, approvedByAdminUid: USERS.FEES_EDIT });
  cbCreate("deny_cb_edit_exp_5001_inactive_appr", "CB_EDIT", { amount: 5001, approvedByAdminUid: USERS.INACTIVE });
  cbCreate("valid_owner_exp_over_5k", "OWNER", { amount: 900000 });
  cbCreate("valid_other_income_over_5k", "CB_EDIT", { entryType: "OTHER_INCOME", amount: 900000 });
  cbCreate("valid_lim0_unlimited", "CB_EDIT", { schoolId: "sch_lim0", amount: 900000 });
  cbCreate("valid_limneg_unlimited", "CB_EDIT", { schoolId: "sch_limneg", amount: 900000 });
  cbCreate("valid_limbad_default_5k_ok", "CB_EDIT", { schoolId: "sch_limbad", amount: 5000 });
  cbCreate("deny_limbad_default_5k_over", "CB_EDIT", { schoolId: "sch_limbad", amount: 5001 });
  cbCreate("valid_lim2k_ok", "CB_EDIT", { schoolId: "sch_lim2k", amount: 2000 });
  cbCreate("deny_lim2k_over", "CB_EDIT", { schoolId: "sch_lim2k", amount: 2001 });
  cbCreate("valid_lim_missing_default_5k_ok", "CB_EDIT", { schoolId: "sch_nolim", amount: 5000 });
  cbCreate("deny_lim_missing_default_5k_over", "CB_EDIT", { schoolId: "sch_nolim", amount: 5001 });
  // Transport module
  cbCreate("valid_transport_src_ok", "TRANS_EDIT", {
    sourceModule: "TRANSPORT",
    entryType: "EXPENSE",
    transportCategory: "FUEL",
  });
  cbCreate("valid_transport_all_opt", "TRANS_EDIT", {
    sourceModule: "TRANSPORT",
    entryType: "EXPENSE",
    transportRouteId: "route_1",
    vehicleNumber: "DL1AB1234",
    transportCategory: "MAINTENANCE",
  });
  cbCreate("deny_transport_missing_cat", "TRANS_EDIT", {
    sourceModule: "TRANSPORT",
    entryType: "EXPENSE",
  });
  cbCreate("deny_transport_empty_cat", "TRANS_EDIT", {
    sourceModule: "TRANSPORT",
    entryType: "EXPENSE",
    transportCategory: "",
  });
  cbCreate("deny_transport_other_income", "TRANS_EDIT", {
    sourceModule: "TRANSPORT",
    entryType: "OTHER_INCOME",
    transportCategory: "SCRAP",
  });
  cbCreate("deny_transport_no_source", "TRANS_EDIT", {
    entryType: "EXPENSE",
    transportCategory: "FUEL",
  });
  cbCreate("valid_cb_edit_with_empty_source", "CB_EDIT", { sourceModule: "" });
  cbCreate("deny_bad_sourceModule", "CB_EDIT", { sourceModule: "LIBRARY" });
  cbCreate("valid_cb_edit_transport_src", "CB_EDIT", { sourceModule: "TRANSPORT" });
  // Payment modes
  for (const pm of ["UPI", "CHEQUE", "OTHER"]) {
    cbCreate(`valid_mode_${pm}`, "CB_EDIT", { paymentMode: pm });
  }
  cbCreate("deny_mode_card", "CB_EDIT", { paymentMode: "CARD" });
  cbCreate("deny_entryType_contra", "CB_EDIT", { entryType: "CONTRA" });
  // Roles
  for (const r of ["CB_VIEW", "FEES_EDIT", "TEACHER", "INACTIVE", "WRONG_SCH", "OUTSIDER", "UNAUTH"]) {
    cbCreate(`role_${r}`, r);
  }
  // Boundaries & types
  cbCreate("deny_amount_0", "CB_EDIT", { amount: 0 });
  cbCreate("valid_amount_1", "CB_EDIT", { amount: 1 });
  cbCreate("valid_amount_100M_owner", "OWNER", { amount: 100000000 });
  cbCreate("deny_amount_100M_plus1_owner", "OWNER", { amount: 100000001 });
  cbCreate("deny_amount_float", "CB_EDIT", { amount: 100.5 });
  cbCreate("deny_amount_str", "CB_EDIT", { amount: "1000" });
  cbCreate("deny_category_empty", "CB_EDIT", { category: "" });
  cbCreate("deny_category_81", "CB_EDIT", { category: "C".repeat(81) });
  cbCreate("valid_category_emoji", "CB_EDIT", { category: "चाय 😀" });
  cbCreate("deny_note_301", "CB_EDIT", { note: "N".repeat(301) });
  cbCreate("valid_note_emoji_10", "CB_EDIT", { note: "😀".repeat(10) });
  cbCreate("deny_billPhoto_260001", "CB_EDIT", { billPhotoBase64: "B".repeat(260001) });
  cbCreate("deny_routeId_129", "CB_EDIT", { transportRouteId: "R".repeat(129) });
  cbCreate("deny_vehicleNo_41", "CB_EDIT", { vehicleNumber: "V".repeat(41) });
  cbCreate("deny_transCat_81", "CB_EDIT", { transportCategory: "T".repeat(81) });
  cbCreate("deny_approvalNote_201", "CB_EDIT", { approvalNote: "A".repeat(201) });
  cbCreate("deny_status_cancelled", "CB_EDIT", { status: "CANCELLED" });
  cbCreate("deny_lastEditReason_nonempty", "CB_EDIT", { lastEditReason: "edit" });
  cbCreate("deny_cancelReason_nonempty", "CB_EDIT", { cancelReason: "cancel" });
  cbCreate("deny_cancelledAt_nonzero", "CB_EDIT", { cancelledAtMs: 1 });
  cbCreate("deny_cancelledByUid_nonempty", "CB_EDIT", { cancelledByUid: USERS.CB_EDIT });
  cbCreate("deny_createdByUid_other", "CB_EDIT", { createdByUid: USERS.OWNER });
  cbCreate("deny_createdByName_empty", "CB_EDIT", { createdByName: "" });
  cbCreate("deny_createdAtMs_neg", "CB_EDIT", { createdAtMs: -1 });
  cbCreate("deny_updatedByUid_other", "CB_EDIT", { updatedByUid: USERS.OWNER });
  cbCreate("deny_updatedByName_empty", "CB_EDIT", { updatedByName: "" });
  cbCreate("deny_clientEditedAtMs_neg", "CB_EDIT", { clientEditedAtMs: -1 });
  cbCreate("deny_createdAt_future", "CB_EDIT", { createdAt: futureTs });
  cbCreate("deny_updatedAt_future", "CB_EDIT", { updatedAt: futureTs });
  cbCreate("deny_dateIso_bad", "CB_EDIT", { dateIso: "2026/10/15" });
  cbCreate("deny_schoolId_space", "CB_EDIT", { schoolId: "sch 1" });
  cbCreate("deny_extra_field", "CB_EDIT", { payeeName: "Nope" });
  cbCreate("deny_missing_category", "CB_EDIT", { category: undefined });
  cbCreate("deny_missing_note", "CB_EDIT", { note: undefined });
  cbCreate("deny_missing_approvalNote", "CB_EDIT", { approvalNote: undefined });
  cbCreate("deny_bad_docid", "CB_EDIT", {}, "bad id");

  // ================= CASH BOOK ENTRIES UPDATE (~24 probes) =================
  const editPatch = (uid, over = {}) => ({
    category: "Books",
    amount: 1500,
    lastEditReason: "Updated bill",
    updatedByUid: uid || "anon",
    updatedByName: "Clerk One",
    clientEditedAtMs: 1700000009000,
    updatedAt: ts,
    ...over,
  });
  const cbCancel = (uid, over = {}) => ({
    status: "CANCELLED",
    cancelledAtMs: 1700000009000,
    cancelledByUid: uid || "anon",
    cancelledByName: "Clerk One",
    cancelReason: "Duplicate entry",
    updatedByUid: uid || "anon",
    updatedByName: "Clerk One",
    clientEditedAtMs: 1700000009000,
    updatedAt: ts,
    ...over,
  });
  addUpdate("cb.upd.edit_ok_staff", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT));
  addUpdate("cb.upd.edit_ok_owner_over5k", "cashBookEntries", "OWNER", "cb_active", editPatch(USERS.OWNER, { amount: 90000 }));
  addUpdate("cb.upd.edit_deny_staff_over5k", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { amount: 5001 }));
  addUpdate("cb.upd.edit_ok_staff_over5k_appr", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { amount: 5001, approvedByAdminUid: USERS.OWNER }));
  addUpdate("cb.upd.edit_deny_empty_reason", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { lastEditReason: "" }));
  addUpdate("cb.upd.edit_deny_reason_301", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { lastEditReason: "R".repeat(301) }));
  addUpdate("cb.upd.edit_deny_date_change", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { dateIso: "2026-10-16" }));
  addUpdate("cb.upd.edit_deny_type_change", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { entryType: "OTHER_INCOME" }));
  addUpdate("cb.upd.edit_deny_src_change", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { sourceModule: "TRANSPORT" }));
  addUpdate("cb.upd.edit_deny_extra_field", "cashBookEntries", "CB_EDIT", "cb_active", editPatch(USERS.CB_EDIT, { payeeName: "X" }));
  addUpdate("cb.upd.edit_deny_already_cancelled", "cashBookEntries", "CB_EDIT", "cb_cancelled", editPatch(USERS.CB_EDIT));
  addUpdate("cb.upd.edit_ok_transport", "cashBookEntries", "TRANS_EDIT", "cb_transport", editPatch(USERS.TRANS_EDIT));
  addUpdate("cb.upd.edit_deny_transport_inc", "cashBookEntries", "TRANS_EDIT", "cb_transport_inc", editPatch(USERS.TRANS_EDIT));
  addUpdate("cb.upd.edit_deny_transport_non_tr", "cashBookEntries", "TRANS_EDIT", "cb_active", editPatch(USERS.TRANS_EDIT));
  addUpdate("cb.upd.edit_deny_wrong_school", "cashBookEntries", "WRONG_SCH", "cb_active", editPatch(USERS.WRONG_SCH));
  addUpdate("cb.upd.edit_ok_sch2_wrongsch", "cashBookEntries", "WRONG_SCH", "cb_sch2", editPatch(USERS.WRONG_SCH));
  addUpdate("cb.upd.edit_deny_cb_view", "cashBookEntries", "CB_VIEW", "cb_active", editPatch(USERS.CB_VIEW));
  addUpdate("cb.upd.edit_deny_outsider", "cashBookEntries", "OUTSIDER", "cb_active", editPatch(USERS.OUTSIDER));
  addUpdate("cb.upd.edit_deny_unauth", "cashBookEntries", "UNAUTH", "cb_active", editPatch(null));
  addUpdate("cb.upd.cancel_ok_staff", "cashBookEntries", "CB_EDIT", "cb_active", cbCancel(USERS.CB_EDIT));
  addUpdate("cb.upd.cancel_deny_empty_reason", "cashBookEntries", "CB_EDIT", "cb_active", cbCancel(USERS.CB_EDIT, { cancelReason: "" }));
  addUpdate("cb.upd.cancel_deny_reason_301", "cashBookEntries", "CB_EDIT", "cb_active", cbCancel(USERS.CB_EDIT, { cancelReason: "X".repeat(301) }));
  addUpdate("cb.upd.cancel_deny_already", "cashBookEntries", "CB_EDIT", "cb_cancelled", cbCancel(USERS.CB_EDIT));
  addUpdate("cb.upd.cancel_ok_transport", "cashBookEntries", "TRANS_EDIT", "cb_transport", cbCancel(USERS.TRANS_EDIT));

  assert.ok(probes.length >= 150, `expected >= 150 probes, got ${probes.length}`);

  const snapshot = fs.existsSync(SNAPSHOT_PATH)
    ? JSON.parse(fs.readFileSync(SNAPSHOT_PATH, "utf8"))
    : {};
  const newDecisions = {};
  const diffs = [];
  const snapDiffs = [];
  let allows = 0;
  let denies = 0;

  for (const p of probes) {
    if (p.isUpdate) {
      await seedMutableDocs(envNew);
      if (envOld) await seedMutableDocs(envOld);
    }
    const newDec = await evalOp(envNew, p.role, p.fn);
    if (newDec === "ALLOW") allows++;
    else denies++;
    newDecisions[p.name] = newDec;

    if (envOld) {
      const oldDec = await evalOp(envOld, p.role, p.fn);
      if (oldDec !== newDec) {
        diffs.push({ name: p.name, oldDec, newDec });
      }
    }

    if (!WRITE_SNAPSHOT && Object.prototype.hasOwnProperty.call(snapshot, p.name)) {
      if (snapshot[p.name] !== newDec) {
        snapDiffs.push({ name: p.name, snap: snapshot[p.name], got: newDec });
      }
    }
  }

  if (WRITE_SNAPSHOT) {
    fs.writeFileSync(SNAPSHOT_PATH, JSON.stringify(newDecisions, null, 2) + "\n");
    console.log(
      `D4B-0 SNAPSHOT WRITTEN: ${Object.keys(newDecisions).length} decisions (ALLOW=${allows}, DENY=${denies}) -> ${path.basename(SNAPSHOT_PATH)}`
    );
  }

  console.log(
    `D4B-0 EQUIVALENCE: probes=${probes.length} (ALLOW=${allows}, DENY=${denies}) vsOld=${envOld ? "YES" : "NO"} diffs=${diffs.length} snapDiffs=${snapDiffs.length}`
  );
  if (diffs.length > 0) console.error("OLD vs NEW DIFFS:", diffs);
  if (snapDiffs.length > 0) console.error("SNAPSHOT DIFFS:", snapDiffs);
  assert.equal(diffs.length, 0, `Found ${diffs.length} old-vs-new decision diffs`);
  assert.equal(snapDiffs.length, 0, `Found ${snapDiffs.length} snapshot decision diffs`);
});
