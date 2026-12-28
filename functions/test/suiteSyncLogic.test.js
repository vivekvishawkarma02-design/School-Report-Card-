const test = require("node:test");
const assert = require("node:assert/strict");
const {
  registerParentSuiteAccessCore,
  verifyOnlineFeeGatewayIntentCore,
  ALLOWED_UI_PATTERNS,
} = require("../lib/suiteSyncLogic");

function makeStore({ members = new Set(), children = new Set(), studentLinks = new Set(), owners = new Set() } = {}) {
  const links = [];
  const intents = [];
  return {
    links,
    intents,
    async isActiveOrgMember(orgId, uid) {
      return members.has(`${orgId}:${uid}`);
    },
    async hasLinkedGuardianChild(orgId, uid) {
      return children.has(`${orgId}:${uid}`);
    },
    async hasLinkedGuardianStudent(orgId, uid, studentId) {
      return studentLinks.has(`${orgId}:${uid}:${studentId}`);
    },
    async isActiveOrgOwner(orgId, uid) {
      return owners.has(`${orgId}:${uid}`);
    },
    async upsertGuardianLink(orgId, uid) {
      links.push({ orgId, uid });
    },
    async saveGatewayIntent(payload) {
      intents.push(payload);
    },
  };
}

test("registerParentSuiteAccessCore grants verified guardian and rejects strangers", async () => {
  const store = makeStore({ children: new Set(["org1:parent_1"]) });
  const ok = await registerParentSuiteAccessCore(store, { callerUid: "parent_1", orgId: "org1" });
  assert.equal(ok.granted, true);
  assert.equal(ok.role, "guardian");
  assert.equal(store.links.length, 1);

  await assert.rejects(
    () => registerParentSuiteAccessCore(store, { callerUid: "stranger_1", orgId: "org1" }),
    /No active child link found/
  );
});

test("verifyOnlineFeeGatewayIntentCore enforces guardian studentId ownership, reference sanitization & records intent", async () => {
  const store = makeStore({
    members: new Set(["org1:staff_1"]),
    children: new Set(["org1:parent_1"]),
    studentLinks: new Set(["org1:parent_1:stu_1"]),
  });
  const res = await verifyOnlineFeeGatewayIntentCore(store, {
    callerUid: "parent_1",
    orgId: "org1",
    studentId: "stu_1",
    referenceId: "RCP-2026-88",
    amountPaise: 250000,
    upiUri: "upi://pay?pa=school@sbi&pn=Model&am=2500",
    nowMs: 1700000000000,
  });
  assert.equal(res.status, "RECORDED");
  assert.equal(store.intents.length, 1);
  assert.equal(store.intents[0].amountPaise, 250000);

  // Guardian cannot record an intent for a different student they are not linked to
  await assert.rejects(
    () =>
      verifyOnlineFeeGatewayIntentCore(store, {
        callerUid: "parent_1",
        orgId: "org1",
        studentId: "stu_other",
        referenceId: "RCP-2026-89",
        amountPaise: 250000,
        upiUri: "upi://pay?pa=school@sbi&pn=Model&am=2500",
      }),
    /not authorized for this student/
  );

  // Staff member can still record for any student in their org
  const staffOk = await verifyOnlineFeeGatewayIntentCore(store, {
    callerUid: "staff_1",
    orgId: "org1",
    studentId: "stu_other",
    referenceId: "RCP-2026-90",
    amountPaise: 100000,
    upiUri: "upi://pay?pa=school@sbi&pn=Model&am=1000",
  });
  assert.equal(staffOk.status, "RECORDED");

  // Reject path-injection referenceId
  await assert.rejects(
    () =>
      verifyOnlineFeeGatewayIntentCore(store, {
        callerUid: "staff_1",
        orgId: "org1",
        studentId: "stu_other",
        referenceId: "BAD/REF",
        amountPaise: 100000,
        upiUri: "upi://pay?pa=school@sbi&pn=Model&am=1000",
      }),
    /Invalid payment reference/
  );

  await assert.rejects(
    () =>
      verifyOnlineFeeGatewayIntentCore(store, {
        callerUid: "parent_1",
        orgId: "org1",
        studentId: "stu_1",
        referenceId: "RCP-BAD",
        amountPaise: 250000,
        upiUri: "http://evil.example.com",
      }),
    /upi:\/\/pay\?/
  );
  assert.equal(ALLOWED_UI_PATTERNS.has("AURORA_GLASS"), true);
  assert.equal(ALLOWED_UI_PATTERNS.has("CLEAN_PAPER"), true);
  assert.equal(ALLOWED_UI_PATTERNS.has("ROYAL_CAMPUS"), true);
});
