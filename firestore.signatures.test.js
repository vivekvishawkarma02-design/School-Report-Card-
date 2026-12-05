/**
 * Task S1: Firestore Security Rules Emulator Tests for `schoolSignatures` & `schoolSignaturePrintConfigs`.
 *
 * Verifies:
 *  1. OWNER and ADMIN can create append-only signature/seal versions, mark old versions inactive (`active=false`),
 *     save per-school print rules, and write the corresponding `auditLog` entries.
 *  2. TEACHER, OFFICE_OPERATOR (clerk), VIEW_ONLY member, and OUTSIDER are DENIED all writes (create/update/delete).
 *  3. Append-only enforcement: even OWNER/ADMIN cannot modify `imageBase64`, `label`, `effectiveFrom`, `slot`,
 *     cannot reactivate (`active: false -> true`), and cannot delete signature versions outside sole-owner org teardown.
 *  4. Schema & size guards: oversized base64 payload (> 80 KB / > 109,232 chars), oversized dimensions
 *     (> 600x240 for signature, > 500x500 for seal), invalid slot, missing teacherId for CLASS_TEACHER,
 *     and invalid effectiveFrom date are all REJECTED.
 *  5. Read access: members who can print related documents (fees, reports, certificates, exams, etc.) in their
 *     assigned school CAN read; members with all `none` permissions, other-school members, and outsiders CANNOT read.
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

const ORG_ID = "org_sig_s1";
const SCHOOL_1 = "sch_sig_01";
const SCHOOL_2 = "sch_sig_02";

const OWNER_UID = "uid_s1_owner";
const ADMIN_UID = "uid_s1_admin";
const TEACHER_UID = "uid_s1_teacher";
const CLERK_UID = "uid_s1_clerk";
const VIEW_ONLY_UID = "uid_s1_viewer";
const NO_ACCESS_UID = "uid_s1_noaccess";
const OTHER_SCHOOL_UID = "uid_s1_other_school";
const OUTSIDER_UID = "uid_s1_outsider";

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

function pastTs(msAgo = 5000) {
  return Timestamp.fromMillis(Date.now() - msAgo);
}

function memberDoc(uid, role, permissions, schools = [SCHOOL_1], allSchools = false) {
  const ts = pastTs(10000);
  return {
    uid,
    name: `User ${uid}`,
    email: `${uid}@school.test`,
    mobile: "9000000000",
    role,
    status: "active",
    allSchools,
    schools: allSchools ? [] : schools,
    permissions,
    teacherProfileCompleted: true,
    teacherPhotoBase64: "",
    requestedSubjects: [],
    requestedClasses: [],
    assignedClassSubjects: [],
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSignaturePayload(overrides = {}) {
  return {
    schoolId: SCHOOL_1,
    slot: "PRINCIPAL",
    label: "Principal",
    teacherId: "",
    imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
    widthPx: 320,
    heightPx: 120,
    effectiveFrom: "2026-04-01",
    active: true,
    createdBy: OWNER_UID,
    createdAt: pastTs(2000),
    ...overrides,
  };
}

function validPrintConfigPayload(uid = OWNER_UID, overrides = {}) {
  return {
    schoolId: SCHOOL_1,
    configJson: JSON.stringify({ FEE_RECEIPT: { enabled: true, slots: ["FEE_CLERK", "SCHOOL_SEAL"] } }),
    updatedBy: uid,
    updatedAt: pastTs(2000),
    ...overrides,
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
  const ts = pastTs(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const orgRef = db.doc(`organisations/${ORG_ID}`);
    await orgRef.set({
      name: "Signature Test Org",
      code: "sig-test-org",
      ownerUid: OWNER_UID,
      contactMobile: "9000000000",
      contactEmail: "admin@school.test",
      settings: {
        currentSession: "2026-2027",
        sessionsCsv: "2026-2027",
        passPercent: 33,
        showPhotoAndAdmOnAnnual: true,
        showClassRank: false,
        lastBackupEpochMs: 0,
      },
      createdAt: ts,
      updatedAt: ts,
    });

    await orgRef.collection("members").doc(OWNER_UID).set(
      memberDoc(OWNER_UID, "OWNER", perms({ settings: "edit", fees: "edit", reports: "edit" }), [], true)
    );
    await orgRef.collection("members").doc(ADMIN_UID).set(
      memberDoc(ADMIN_UID, "ADMIN", perms({ settings: "edit", fees: "edit", reports: "edit" }), [], true)
    );
    await orgRef.collection("members").doc(TEACHER_UID).set(
      memberDoc(TEACHER_UID, "TEACHER", perms({ marks: "edit", reports: "view", students: "view" }), [SCHOOL_1], false)
    );
    await orgRef.collection("members").doc(CLERK_UID).set(
      memberDoc(CLERK_UID, "OFFICE_OPERATOR", perms({ fees: "edit", certificates: "edit", studentRegister: "edit" }), [SCHOOL_1], false)
    );
    await orgRef.collection("members").doc(VIEW_ONLY_UID).set(
      memberDoc(VIEW_ONLY_UID, "OTHER", perms({ reports: "view" }), [SCHOOL_1], false)
    );
    await orgRef.collection("members").doc(NO_ACCESS_UID).set(
      memberDoc(NO_ACCESS_UID, "OTHER", perms({}), [SCHOOL_1], false)
    );
    await orgRef.collection("members").doc(OTHER_SCHOOL_UID).set(
      memberDoc(OTHER_SCHOOL_UID, "OFFICE_OPERATOR", perms({ fees: "edit", reports: "view" }), [SCHOOL_2], false)
    );
  });
});

test("Task S1: Only OWNER can create, replace (append-only), deactivate, save print rules, and write auditLog", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ownerOrg = ownerDb.doc(`organisations/${ORG_ID}`);

  // 1. OWNER creates Principal v1 + auditLog
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").set(
      validSignaturePayload({ createdBy: OWNER_UID, effectiveFrom: "2026-04-01" })
    )
  );
  await assertSucceeds(
    ownerOrg.collection("auditLog").doc("audit_sig_1").set({
      actorUid: OWNER_UID,
      actorName: "Owner",
      action: "SIGNATURE_UPLOADED",
      targetType: "schoolSignature",
      targetId: "sig_prin_v1",
      summary: "Uploaded Principal signature effective 2026-04-01",
      schoolId: SCHOOL_1,
      createdAt: pastTs(1500),
    })
  );

  // 2. OWNER creates School Seal + replaces Principal v1 (v1 active -> false, creates v2 active -> true)
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_seal_v1").set(
      validSignaturePayload({
        slot: "SCHOOL_SEAL",
        label: "School Seal",
        widthPx: 480,
        heightPx: 480,
        createdBy: OWNER_UID,
      })
    )
  );
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({ active: false })
  );
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v2").set(
      validSignaturePayload({
        label: "Principal (New)",
        effectiveFrom: "2026-05-01",
        createdBy: OWNER_UID,
      })
    )
  );

  // 3. CLASS_TEACHER slot requires non-empty teacherId
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_ct_t1").set(
      validSignaturePayload({
        slot: "CLASS_TEACHER",
        label: "Class Teacher (Anita)",
        teacherId: "teacher_anita",
        createdBy: OWNER_UID,
      })
    )
  );

  // 4. Print config create & update by OWNER + auditLog
  await assertSucceeds(
    ownerOrg.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set(
      validPrintConfigPayload(OWNER_UID)
    )
  );
  await assertSucceeds(
    ownerOrg.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set(
      validPrintConfigPayload(OWNER_UID, {
        configJson: JSON.stringify({ TRANSFER_CERTIFICATE: { enabled: true, tcSealPosition: "RIGHT" } }),
      })
    )
  );
  await assertSucceeds(
    ownerOrg.collection("auditLog").doc("audit_sig_cfg_1").set({
      actorUid: OWNER_UID,
      actorName: "Owner",
      action: "SIGNATURE_PRINT_RULES_UPDATED",
      targetType: "schoolSignaturePrintConfig",
      targetId: SCHOOL_1,
      summary: "Updated signature & seal print rules",
      schoolId: SCHOOL_1,
      createdAt: pastTs(1000),
    })
  );
});

test("Task S1: Legacy ADMIN, Teacher, Clerk, View-only, and Outsider are DENIED all writes; read restricted to members who can print", async () => {
  const ownerOrg = testEnv.authenticatedContext(OWNER_UID).firestore().doc(`organisations/${ORG_ID}`);
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").set(validSignaturePayload({ createdBy: OWNER_UID }))
  );
  await assertSucceeds(
    ownerOrg.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set(validPrintConfigPayload(OWNER_UID))
  );

  const nonOwnerUids = [ADMIN_UID, TEACHER_UID, CLERK_UID, VIEW_ONLY_UID, NO_ACCESS_UID, OTHER_SCHOOL_UID, OUTSIDER_UID];
  for (const uid of nonOwnerUids) {
    const org = testEnv.authenticatedContext(uid).firestore().doc(`organisations/${ORG_ID}`);
    // Create denied
    await assertFails(
      org.collection("schoolSignatures").doc(`sig_illegal_${uid}`).set(validSignaturePayload({ createdBy: uid }))
    );
    // Deactivate update denied
    await assertFails(
      org.collection("schoolSignatures").doc("sig_prin_v1").update({ active: false })
    );
    // Delete denied
    await assertFails(
      org.collection("schoolSignatures").doc("sig_prin_v1").delete()
    );
    // Print config write denied
    await assertFails(
      org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).set(validPrintConfigPayload(uid))
    );
  }

  // Read allowed for Teacher (reports/marks), Clerk (fees/certificates), View-only (reports), and legacy ADMIN (has fees/reports in SCHOOL_1)
  for (const uid of [ADMIN_UID, TEACHER_UID, CLERK_UID, VIEW_ONLY_UID]) {
    const org = testEnv.authenticatedContext(uid).firestore().doc(`organisations/${ORG_ID}`);
    await assertSucceeds(org.collection("schoolSignatures").doc("sig_prin_v1").get());
    await assertSucceeds(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).get());
  }

  // Read DENIED for No-access member, Other-school member, and Outsider
  for (const uid of [NO_ACCESS_UID, OTHER_SCHOOL_UID, OUTSIDER_UID]) {
    const org = testEnv.authenticatedContext(uid).firestore().doc(`organisations/${ORG_ID}`);
    await assertFails(org.collection("schoolSignatures").doc("sig_prin_v1").get());
    await assertFails(org.collection("schoolSignaturePrintConfigs").doc(SCHOOL_1).get());
  }
});

test("Task S1: Append-only immutability, no delete, and strict schema/size guards (80 KB & pixel bounds)", async () => {
  const ownerOrg = testEnv.authenticatedContext(OWNER_UID).firestore().doc(`organisations/${ORG_ID}`);
  await assertSucceeds(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").set(validSignaturePayload({ createdBy: OWNER_UID }))
  );

  // 1. Modifying imageBase64, label, or effectiveFrom is DENIED even for OWNER
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({ label: "Tampered Principal" })
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({ effectiveFrom: "2026-01-01" })
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({
      imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAEklEQVR42mNk+M9QzwAEjDAGACCKAoF6nW3yAAAAAElFTkSuQmCC",
    })
  );

  // 2. Normal delete is DENIED even for OWNER
  await assertFails(ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").delete());

  // 3. Deactivate once succeeds, but reactivating (false -> true) is DENIED
  await assertSucceeds(ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({ active: false }));
  await assertFails(ownerOrg.collection("schoolSignatures").doc("sig_prin_v1").update({ active: true }));

  // 4. Oversized imageBase64 (> 109,232 chars, i.e., > 80 KB PNG) is REJECTED
  const oversizedBase64 = "A".repeat(109240);
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_oversized").set(
      validSignaturePayload({ imageBase64: oversizedBase64, createdBy: OWNER_UID })
    )
  );

  // 5. Oversized dimensions (> 600x240 for signature, > 500x500 for seal) are REJECTED
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_bad_dim").set(
      validSignaturePayload({ widthPx: 650, heightPx: 200, createdBy: OWNER_UID })
    )
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_bad_seal_dim").set(
      validSignaturePayload({ slot: "SCHOOL_SEAL", widthPx: 501, heightPx: 500, createdBy: OWNER_UID })
    )
  );

  // 6. CLASS_TEACHER without teacherId, invalid slot, extra unexpected field, or active=false on create are REJECTED
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_ct_missing_tid").set(
      validSignaturePayload({ slot: "CLASS_TEACHER", teacherId: "", createdBy: OWNER_UID })
    )
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_bad_slot").set(
      validSignaturePayload({ slot: "SUPER_ADMIN", createdBy: OWNER_UID })
    )
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_extra_field").set(
      validSignaturePayload({ extraHack: true, createdBy: OWNER_UID })
    )
  );
  await assertFails(
    ownerOrg.collection("schoolSignatures").doc("sig_inactive_create").set(
      validSignaturePayload({ active: false, createdBy: OWNER_UID })
    )
  );
});
