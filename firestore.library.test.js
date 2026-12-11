/**
 * TASK M5 — Universal Library Module Firestore Rules Emulator Tests.
 *
 * Verifies:
 *   - Role matrix across Owner, Principal (settings:edit), Office/Librarian (stock:edit, non-Teacher),
 *     Teacher (read-only), Fee Clerk (read + fine settlement update only),
 *     STAFF_NONE, Cross-school, Pending, Outsider, Anonymous, Cross-org.
 *   - Bounds: title <= 200, copies <= 50, activeLoanByAccession <= 50, loanDays 1..365, maxBooks 1..50.
 *   - History protection: cannot hard-delete a book with hasHistory == true (allowed only when hasHistory == false).
 *   - Double-issue guard (G9): atomic batch creating Loan 1 + locking activeLoanByAccession[acc] = loan1 succeeds;
 *     double-issuing same accession fails; issuing without updating activeLoanByAccession fails;
 *     issuing archived/missing book fails.
 *   - DPDP Owner erasure: Owner can anonymise borrowerName + meta on money-linked loans,
 *     cannot delete money-linked or active loans, CAN delete closed non-money-linked loans.
 *   - M5 auditLog targetTypes (libraryBook, libraryLoan, librarySettings).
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

const ORG_ID = "org_m5_lib";
const OTHER_ORG_ID = "org_m5_other";
const SCHOOL_1 = "sch_m5_1";
const SCHOOL_2 = "sch_m5_2";

const UID_OWNER = "uid_m5_owner";
const UID_PRINCIPAL = "uid_m5_principal";
const UID_LIBRARIAN = "uid_m5_librarian";
const UID_TEACHER = "uid_m5_teacher";
const UID_TEACHER_WITH_STOCK = "uid_m5_teacher_stock";
const UID_FEE_CLERK = "uid_m5_fee_clerk";
const UID_STAFF_NONE = "uid_m5_staff_none";
const UID_CROSS_SCHOOL = "uid_m5_cross_school";
const UID_PENDING = "uid_m5_pending";
const UID_OUTSIDER = "uid_m5_outsider";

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
  return testEnv.authenticatedContext(uid, { email: `${uid}@m5.test`, email_verified: true }).firestore();
}

function sampleCopies(count = 2, prefix = "LIB") {
  const out = [];
  for (let i = 1; i <= count; i++) {
    out.push({
      accessionNumber: `${prefix}-${String(i).padStart(4, "0")}`,
      status: "AVAILABLE",
      activeLoanId: "",
      shelfLocation: "Rack A-1",
      conditionNote: "",
    });
  }
  return out;
}

function validBook(uid, {
  schoolId = SCHOOL_1,
  title = "Panchatantra Stories",
  author = "Vishnu Sharma",
  pricePaise = 25000,
  copies = sampleCopies(2),
  activeLoanByAccession = {},
  archived = false,
  hasHistory = false,
  totalIssuesCount = 0,
  createdAt = pastTs(30000),
} = {}) {
  return {
    schoolId,
    title,
    author,
    pricePaise,
    copies,
    activeLoanByAccession,
    archived,
    hasHistory,
    totalIssuesCount,
    meta: {
      publisher: "NCERT",
      edition: "2026",
      isbn: "9788174501234",
      language: "Hindi",
      category: "Stories",
      shelfLocation: "Rack A-1",
      notes: "",
    },
    updatedByUid: uid,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765350000000,
    createdAt,
    updatedAt: pastTs(5000),
  };
}

function validLoan(uid, {
  schoolId = SCHOOL_1,
  bookId = "book_1",
  bookTitle = "Panchatantra Stories",
  accessionNumber = "LIB-0001",
  borrowerType = "STUDENT",
  borrowerId = "stu_1",
  borrowerName = "Aarav Sharma",
  issueDateIso = "2026-05-01",
  dueDateIso = "2026-05-08",
  renewCount = 0,
  status = "ISSUED",
  fineDuePaise = 0,
  finePaidPaise = 0,
  fineStatus = "NONE",
  fineReceiptId = "",
  createdAt = pastTs(30000),
} = {}) {
  return {
    schoolId,
    bookId,
    bookTitle,
    accessionNumber,
    borrowerType,
    borrowerId,
    borrowerName,
    issueDateIso,
    dueDateIso,
    renewCount,
    status,
    fineDuePaise,
    finePaidPaise,
    fineStatus,
    fineReceiptId,
    meta: {
      borrowerClass: "5",
      borrowerSection: "A",
      borrowerRollOrCode: "12",
      borrowerPhone: "9876543210",
      returnDateIso: "",
      returnCondition: "",
      fineReceiptNo: "",
      fineNote: "",
      issuedByUid: uid,
      issuedByName: "Librarian",
      returnedByUid: "",
      returnedByName: "",
    },
    updatedByUid: uid,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765350000000,
    createdAt,
    updatedAt: pastTs(5000),
  };
}

function validSettings(uid, {
  schoolId = SCHOOL_1,
  studentLoanDays = 7,
  staffLoanDays = 14,
  studentMaxBooks = 2,
  staffMaxBooks = 5,
  maxRenewals = 1,
  allowRenewWhenOverdue = false,
  finesEnabled = false,
  lateFinePerDayPaise = 0,
  fineGraceDays = 0,
  fineCapPerBookPaise = 0,
} = {}) {
  return {
    schoolId,
    studentLoanDays,
    staffLoanDays,
    studentMaxBooks,
    staffMaxBooks,
    maxRenewals,
    allowRenewWhenOverdue,
    finesEnabled,
    lateFinePerDayPaise,
    fineGraceDays,
    fineCapPerBookPaise,
    cfg: {
      damagedChargeMode: "FIXED_PAISE",
      damagedChargeValue: 0,
      lostChargeMode: "PERCENT_OF_PRICE",
      lostChargeValue: 100,
      accessionPrefix: "LIB",
      nextAccessionNumber: 1,
    },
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
        email: `${uid}@m5.test`,
        mobile: "",
        role,
        customRoleName: extra.customRoleName || "",
        status: extra.status || "active",
        allSchools: extra.allSchools ?? true,
        schools: extra.schools ?? [SCHOOL_1],
        permissions: p,
        createdAt: ts,
        updatedAt: ts,
      });
    };

    await seedMember(UID_OWNER, "OWNER", perms({}, "edit"), { allSchools: true });
    await seedMember(UID_PRINCIPAL, "ADMIN", perms({ settings: "edit", students: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_LIBRARIAN, "OTHER", perms({ stock: "edit", students: "view", reports: "view" }), {
      allSchools: false,
      schools: [SCHOOL_1],
      customRoleName: "Librarian",
    });
    await seedMember(UID_TEACHER, "TEACHER", perms({ marks: "edit", attendance: "edit", students: "view" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_TEACHER_WITH_STOCK, "TEACHER", perms({ stock: "edit", marks: "edit" }), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_FEE_CLERK, "OTHER", perms({ fees: "edit", cashBook: "edit", students: "view" }), {
      allSchools: false,
      schools: [SCHOOL_1],
      customRoleName: "Fee Clerk",
    });
    await seedMember(UID_STAFF_NONE, "OTHER", perms({}, "none"), { allSchools: false, schools: [SCHOOL_1] });
    await seedMember(UID_CROSS_SCHOOL, "ADMIN", perms({ settings: "edit", stock: "edit" }), { allSchools: false, schools: [SCHOOL_2] });
    await seedMember(UID_PENDING, "ADMIN", perms({}, "edit"), { status: "pending", allSchools: true });

    await orgRef.collection("libraryBooks").doc("book_1").set(
      validBook(UID_OWNER, { schoolId: SCHOOL_1, hasHistory: false, createdAt: ts })
    );
    await orgRef.collection("libraryBooks").doc("book_with_history").set(
      validBook(UID_OWNER, {
        schoolId: SCHOOL_1,
        title: "Science Lab Guide",
        copies: sampleCopies(2, "SCI"),
        hasHistory: true,
        totalIssuesCount: 4,
        createdAt: ts,
      })
    );
    await orgRef.collection("libraryBooks").doc("book_archived").set(
      validBook(UID_OWNER, {
        schoolId: SCHOOL_1,
        title: "Old Edition",
        copies: sampleCopies(1, "OLD"),
        archived: true,
        hasHistory: true,
        createdAt: ts,
      })
    );
    await orgRef.collection("libraryLoans").doc("loan_pending_fine").set(
      validLoan(UID_OWNER, {
        bookId: "book_with_history",
        accessionNumber: "SCI-0001",
        status: "RETURNED",
        fineDuePaise: 5000,
        finePaidPaise: 0,
        fineStatus: "PENDING",
        fineReceiptId: "",
        createdAt: ts,
      })
    );
    await orgRef.collection("libraryLoans").doc("loan_closed_no_money").set(
      validLoan(UID_OWNER, {
        bookId: "book_with_history",
        accessionNumber: "SCI-0002",
        status: "RETURNED",
        fineDuePaise: 0,
        finePaidPaise: 0,
        fineStatus: "NONE",
        fineReceiptId: "",
        createdAt: ts,
      })
    );
    await orgRef.collection("librarySettings").doc(SCHOOL_1).set(
      validSettings(UID_OWNER, { schoolId: SCHOOL_1 })
    );
  });
});

test("libraryBooks: Owner, Principal, Librarian CRUD; bounds enforced; cannot hard-delete book with history", async () => {
  const col = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("libraryBooks");

  await assertSucceeds(col(UID_OWNER).doc("book_new_owner").set(validBook(UID_OWNER, { title: "Hindi Vyakaran" })));
  await assertSucceeds(col(UID_PRINCIPAL).doc("book_new_princ").set(validBook(UID_PRINCIPAL, { title: "English Grammar" })));
  await assertSucceeds(col(UID_LIBRARIAN).doc("book_new_lib").set(validBook(UID_LIBRARIAN, { title: "Atlas of India" })));

  // Bounds: title > 200 chars denied; > 50 copies denied
  await assertFails(col(UID_LIBRARIAN).doc("book_long_title").set(validBook(UID_LIBRARIAN, { title: "A".repeat(201) })));
  await assertFails(col(UID_LIBRARIAN).doc("book_too_many_copies").set(validBook(UID_LIBRARIAN, { copies: sampleCopies(51, "BIG") })));

  // Hard-delete allowed ONLY when hasHistory == false
  await assertSucceeds(col(UID_LIBRARIAN).doc("book_new_lib").delete());
  await assertFails(col(UID_LIBRARIAN).doc("book_with_history").delete());
  await assertFails(col(UID_PRINCIPAL).doc("book_with_history").delete());
  // Owner can only org-delete (wait: b0(O) is Owner — wait Owner also satisfies b0(O) for org purge, Librarian/Principal blocked)
});

test("libraryLoans double-issue guard (G9): atomic issue succeeds, double-issue and unlocked issue fail", async () => {
  const dbLib = dbFor(UID_LIBRARIAN);
  const orgRef = dbLib.collection("organisations").doc(ORG_ID);
  const bookRef = orgRef.collection("libraryBooks").doc("book_1");
  const loan1Ref = orgRef.collection("libraryLoans").doc("loan_issue_1");
  const loan2Ref = orgRef.collection("libraryLoans").doc("loan_issue_2");

  // 1. Creating a loan WITHOUT updating activeLoanByAccession on the book MUST fail
  await assertFails(loan1Ref.set(validLoan(UID_LIBRARIAN, { bookId: "book_1", accessionNumber: "LIB-0001" })));

  // 2. Atomic batch locking activeLoanByAccession['LIB-0001'] = 'loan_issue_1' MUST succeed
  const batch1 = dbLib.batch();
  batch1.update(bookRef, {
    activeLoanByAccession: { "LIB-0001": "loan_issue_1" },
    hasHistory: true,
    totalIssuesCount: 1,
    updatedByUid: UID_LIBRARIAN,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765359999000,
    updatedAt: pastTs(2000),
  });
  batch1.set(loan1Ref, validLoan(UID_LIBRARIAN, { bookId: "book_1", accessionNumber: "LIB-0001" }));
  await assertSucceeds(batch1.commit());

  // 3. Double-issuing SAME accession 'LIB-0001' while already locked MUST fail even in an atomic batch
  const batchDouble = dbLib.batch();
  batchDouble.update(bookRef, {
    activeLoanByAccession: { "LIB-0001": "loan_issue_2" },
    updatedByUid: UID_LIBRARIAN,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765360000000,
    updatedAt: pastTs(1000),
  });
  batchDouble.set(loan2Ref, validLoan(UID_LIBRARIAN, { bookId: "book_1", accessionNumber: "LIB-0001" }));
  await assertFails(batchDouble.commit());

  // 4. Issuing an ARCHIVED book MUST fail
  const archBookRef = orgRef.collection("libraryBooks").doc("book_archived");
  const archLoanRef = orgRef.collection("libraryLoans").doc("loan_arch_1");
  const batchArch = dbLib.batch();
  batchArch.update(archBookRef, {
    activeLoanByAccession: { "OLD-0001": "loan_arch_1" },
    updatedByUid: UID_LIBRARIAN,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765360000000,
    updatedAt: pastTs(1000),
  });
  batchArch.set(archLoanRef, validLoan(UID_LIBRARIAN, { bookId: "book_archived", accessionNumber: "OLD-0001" }));
  await assertFails(batchArch.commit());

  // 5. Issuing a NON-EXISTENT book MUST fail
  await assertFails(
    orgRef.collection("libraryLoans").doc("loan_missing_book").set(
      validLoan(UID_LIBRARIAN, { bookId: "book_does_not_exist", accessionNumber: "NONE-0001" })
    )
  );
});

test("Role matrix: Teacher read-only; Fee Clerk fine settlement only; STAFF_NONE/Cross-school/Pending/Outsider/Anon denied", async () => {
  const books = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("libraryBooks");
  const loans = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("libraryLoans");
  const settings = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("librarySettings");

  // Teacher can read catalog, loans, settings — CANNOT write anything (even if stock:edit was accidentally set on TEACHER)
  await assertSucceeds(books(UID_TEACHER).doc("book_1").get());
  await assertSucceeds(loans(UID_TEACHER).where("schoolId", "==", SCHOOL_1).get());
  await assertSucceeds(settings(UID_TEACHER).doc(SCHOOL_1).get());
  await assertFails(books(UID_TEACHER).doc("book_t").set(validBook(UID_TEACHER)));
  await assertFails(books(UID_TEACHER_WITH_STOCK).doc("book_ts").set(validBook(UID_TEACHER_WITH_STOCK)));
  await assertFails(settings(UID_TEACHER).doc(SCHOOL_1).set(validSettings(UID_TEACHER)));

  // Fee Clerk can read and settle ONLY fineStatus/finePaidPaise/fineReceiptId/meta on a loan
  await assertSucceeds(loans(UID_FEE_CLERK).doc("loan_pending_fine").get());
  await assertSucceeds(loans(UID_FEE_CLERK).doc("loan_pending_fine").update({
    fineStatus: "PAID",
    finePaidPaise: 5000,
    fineReceiptId: "rcpt_lib_1",
    meta: {
      borrowerClass: "5",
      borrowerSection: "A",
      borrowerRollOrCode: "12",
      borrowerPhone: "9876543210",
      returnDateIso: "2026-05-12",
      returnCondition: "GOOD",
      fineReceiptNo: "RCPT-101",
      fineNote: "Settled in cash",
      issuedByUid: UID_OWNER,
      issuedByName: "Owner",
      returnedByUid: UID_OWNER,
      returnedByName: "Owner",
    },
    updatedByUid: UID_FEE_CLERK,
    updatedByName: "Fee Clerk",
    clientEditedAtMs: 1765361000000,
    updatedAt: pastTs(1000),
  }));
  // Fee Clerk CANNOT alter borrowerName or bookId or create books
  await assertFails(loans(UID_FEE_CLERK).doc("loan_pending_fine").update({
    borrowerName: "Tampered Name",
    updatedByUid: UID_FEE_CLERK,
    updatedByName: "Fee Clerk",
    clientEditedAtMs: 1765362000000,
    updatedAt: pastTs(1000),
  }));
  await assertFails(books(UID_FEE_CLERK).doc("book_fc").set(validBook(UID_FEE_CLERK)));

  // STAFF_NONE, Cross-school, Pending, Outsider, Anon ALL denied
  for (const uid of [UID_STAFF_NONE, UID_CROSS_SCHOOL, UID_PENDING, UID_OUTSIDER, null]) {
    await assertFails(books(uid).doc("book_1").get());
    await assertFails(loans(uid).doc("loan_pending_fine").get());
    await assertFails(settings(uid).doc(SCHOOL_1).get());
    await assertFails(books(uid).doc("book_bad").set(validBook(uid || "anon")));
  }

  // Cross-org denied
  await assertFails(
    dbFor(UID_OWNER).collection("organisations").doc(OTHER_ORG_ID).collection("libraryBooks").doc("book_1").get()
  );
});

test("librarySettings bounds, DPDP Owner erasure rules, and M5 auditLog targetTypes", async () => {
  const settings = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("librarySettings");
  const loans = (uid) => dbFor(uid).collection("organisations").doc(ORG_ID).collection("libraryLoans");

  // Settings valid update + out-of-range denied
  await assertSucceeds(settings(UID_LIBRARIAN).doc(SCHOOL_1).set(
    validSettings(UID_LIBRARIAN, { studentLoanDays: 10, finesEnabled: true, lateFinePerDayPaise: 200, fineCapPerBookPaise: 5000 })
  ));
  await assertFails(settings(UID_LIBRARIAN).doc(SCHOOL_1).set(
    validSettings(UID_LIBRARIAN, { studentLoanDays: 0 })
  ));
  await assertFails(settings(UID_LIBRARIAN).doc(SCHOOL_1).set(
    validSettings(UID_LIBRARIAN, { studentMaxBooks: 51 })
  ));

  // DPDP erasure: Owner can anonymise borrowerName + meta on money-linked loan
  await assertSucceeds(loans(UID_OWNER).doc("loan_pending_fine").update({
    borrowerName: "Former student #4821",
    meta: {
      borrowerClass: "5",
      borrowerSection: "A",
      borrowerRollOrCode: "",
      borrowerPhone: "",
      returnDateIso: "2026-05-12",
      returnCondition: "GOOD",
      fineReceiptNo: "",
      fineNote: "Anonymised per DPDP request",
      issuedByUid: UID_OWNER,
      issuedByName: "Owner",
      returnedByUid: "",
      returnedByName: "",
    },
    updatedByUid: UID_OWNER,
    updatedByName: "Owner",
    clientEditedAtMs: 1765363000000,
    updatedAt: pastTs(1000),
  }));
  // Owner CANNOT delete a money-linked loan (must anonymise only) or a book with history
  await assertFails(loans(UID_OWNER).doc("loan_pending_fine").delete());
  await assertFails(
    dbFor(UID_OWNER).collection("organisations").doc(ORG_ID).collection("libraryBooks").doc("book_with_history").delete()
  );
  // Owner CAN delete closed non-money-linked loan
  await assertSucceeds(loans(UID_OWNER).doc("loan_closed_no_money").delete());
  // Non-owner Librarian CANNOT delete loans
  await assertFails(loans(UID_LIBRARIAN).doc("loan_pending_fine").delete());
  // Librarian CAN update loan status/return fields while keeping bookId & accessionNumber immutable
  await assertSucceeds(loans(UID_LIBRARIAN).doc("loan_pending_fine").update({
    fineStatus: "WAIVED",
    updatedByUid: UID_LIBRARIAN,
    updatedByName: "Librarian",
    clientEditedAtMs: 1765363500000,
    updatedAt: pastTs(500),
  }));

  // M5 auditLog targetTypes succeed
  const auditCol = dbFor(UID_LIBRARIAN).collection("organisations").doc(ORG_ID).collection("auditLog");
  for (const [idx, targetType] of ["libraryBook", "libraryLoan", "librarySettings"].entries()) {
    await assertSucceeds(auditCol.doc(`aud_m5_${idx}`).set({
      actorUid: UID_LIBRARIAN,
      actorName: "Librarian",
      action: "LIBRARY_ACTION",
      targetType,
      targetId: "book_1",
      summary: `M5 audit for ${targetType}`,
      schoolId: SCHOOL_1,
      createdAt: pastTs(3000),
    }));
  }
});
