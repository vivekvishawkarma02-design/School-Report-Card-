const test = require("node:test");
const assert = require("node:assert/strict");
const {
  verifyPurchaseCore,
  handleRtdnNotificationCore,
  hashPurchaseToken,
  DomainFunctionError,
  PRODUCT_ID_TO_PLAN_ID,
} = require("../lib/subscriptionLogic");

function createInMemoryStore({
  owners = new Set(),
  activeCounts = new Map(),
  locks = new Map(),
  orgSubs = new Map(),
  orgPlans = new Map(),
} = {}) {
  return {
    owners,
    activeCounts,
    locks,
    orgSubs,
    orgPlans,
    async isActiveOrgOwner(orgId, uid) {
      return owners.has(`${orgId}:${uid}`);
    },
    async countOrgActiveChildren(orgId) {
      return activeCounts.has(orgId) ? activeCounts.get(orgId) : 0;
    },
    async getPurchaseLock(tokenHash) {
      return locks.get(tokenHash) || null;
    },
    async savePurchaseLockAndOrgSubscription(params) {
      const existing = locks.get(params.tokenHash);
      if (existing && existing.orgId !== params.orgId) {
        return { conflictOrgId: existing.orgId };
      }
      if (params.linkedTokenHash && params.linkedTokenHash !== params.tokenHash) {
        const linked = locks.get(params.linkedTokenHash);
        if (linked && linked.orgId !== params.orgId) {
          return { conflictOrgId: linked.orgId };
        }
      }
      const prevPlan = orgPlans.get(params.orgId);
      const prevHash = prevPlan?.purchaseTokenHash;
      if (prevHash && prevHash !== params.tokenHash && prevHash !== params.linkedTokenHash) {
        const prevLock = locks.get(prevHash);
        if (prevLock && prevLock.orgId === params.orgId) {
          locks.set(prevHash, {
            ...prevLock,
            status: "replaced",
            replacedByTokenHash: params.tokenHash,
            updatedAtMs: params.subscription.updatedAtMs,
          });
        }
      }
      if (params.linkedTokenHash && params.linkedTokenHash !== params.tokenHash) {
        const linked = locks.get(params.linkedTokenHash);
        locks.set(params.linkedTokenHash, {
          ...(linked || {
            productId: params.productId,
            plan: params.subscription.plan,
            ownerUid: params.ownerUid,
            linkedAtMs: params.subscription.updatedAtMs,
          }),
          orgId: params.orgId,
          status: "replaced",
          replacedByTokenHash: params.tokenHash,
          updatedAtMs: params.subscription.updatedAtMs,
        });
      }
      locks.set(params.tokenHash, {
        orgId: params.orgId,
        productId: params.productId,
        plan: params.subscription.plan,
        planId: params.orgPlan.planId,
        ownerUid: params.ownerUid,
        status: "active",
        linkedAtMs: existing ? existing.linkedAtMs : params.subscription.updatedAtMs,
        updatedAtMs: params.subscription.updatedAtMs,
      });
      orgSubs.set(params.orgId, params.subscription);
      orgPlans.set(params.orgId, params.orgPlan);
      return {};
    },
    async updateOrgSubscriptionOnly(orgId, subscription, orgPlan, linkedTokenHash) {
      if (linkedTokenHash && linkedTokenHash !== subscription.purchaseTokenHash) {
        const linked = locks.get(linkedTokenHash);
        if (linked) {
          locks.set(linkedTokenHash, {
            ...linked,
            status: "replaced",
            replacedByTokenHash: subscription.purchaseTokenHash,
            updatedAtMs: subscription.updatedAtMs,
          });
        }
      }
      orgSubs.set(orgId, subscription);
      orgPlans.set(orgId, orgPlan);
    },
  };
}

function makePlaySub({
  productId = "school_plan_vikas",
  state = "SUBSCRIPTION_STATE_ACTIVE",
  ack = "ACKNOWLEDGEMENT_STATE_PENDING",
  basePlanId = "yearly",
  autoRenewEnabled = true,
  expiryIso = "2027-01-01T00:00:00Z",
  obfuscatedOrgId = "org-1",
  linkedPurchaseToken = undefined,
  latestOrderId = "GPA.1234-5678-9012-00001",
} = {}) {
  return {
    subscriptionState: state,
    acknowledgementState: ack,
    latestOrderId,
    linkedPurchaseToken,
    externalAccountIdentifiers: obfuscatedOrgId
      ? { obfuscatedExternalAccountId: obfuscatedOrgId }
      : undefined,
    lineItems: [
      {
        productId,
        expiryTime: expiryIso,
        autoRenewingPlan: { autoRenewEnabled },
        offerDetails: { basePlanId },
      },
    ],
  };
}

test("verifyPurchase: verifies all 4 Set C products x 2 base plans, acknowledges, and never stores raw token", async () => {
  const nowMs = Date.parse("2026-06-01T00:00:00Z");
  const cases = Object.entries(PRODUCT_ID_TO_PLAN_ID);
  assert.equal(cases.length, 4);

  for (const [productId, expectedPlanId] of cases) {
    for (const basePlanId of ["monthly", "yearly"]) {
      const store = createInMemoryStore({
        owners: new Set(["org-1:owner-1"]),
        activeCounts: new Map([["org-1", 250]]),
      });
      const ackCalls = [];
      const rawToken = `secret-raw-token-${productId}-${basePlanId}`;
      const playApi = {
        async getSubscriptionV2() {
          return makePlaySub({
            productId,
            basePlanId,
            state: "SUBSCRIPTION_STATE_ACTIVE",
            latestOrderId: `GPA.ORD-${expectedPlanId}-${basePlanId}`,
          });
        },
        async acknowledgeSubscription(pkg, ackProductId, token) {
          ackCalls.push({ pkg, ackProductId, token });
        },
      };

      const res = await verifyPurchaseCore(
        { store, playApi },
        {
          callerUid: "owner-1",
          orgId: "org-1",
          purchaseToken: rawToken,
          productId,
          basePlanId,
          packageName: "com.vivek.schoolreportcard",
          requestedPackageName: "com.vivek.schoolreportcard",
          nowMs,
        }
      );

      assert.equal(res.acknowledged, true);
      assert.equal(ackCalls.length, 1);
      assert.equal(ackCalls[0].ackProductId, productId);
      assert.equal(res.orgPlan.planId, expectedPlanId);
      assert.equal(res.orgPlan.state, "ACTIVE_PAID");
      assert.equal(res.orgPlan.basePlanId, basePlanId);
      assert.equal(res.orgPlan.productId, productId);
      assert.equal(res.orgPlan.latestOrderId, `GPA.ORD-${expectedPlanId}-${basePlanId}`);
      assert.equal(res.orgPlan.verifiedAtMs, nowMs);
      assert.equal(res.orgPlan.overLimit, false);
      assert.equal(res.orgPlan.purchaseTokenHash, hashPurchaseToken(rawToken));
      assert.notEqual(res.orgPlan.purchaseTokenHash, rawToken);
      assert.equal(JSON.stringify(store.orgPlans.get("org-1")).includes(rawToken), false);
      assert.equal(JSON.stringify(store.orgSubs.get("org-1")).includes(rawToken), false);
    }
  }
});

test("verifyPurchase: legacy school_ad_free maps to capacity-appropriate Set C tier", async () => {
  const store = createInMemoryStore({
    owners: new Set(["org-1:owner-1"]),
    activeCounts: new Map([["org-1", 420]]),
  });
  const playApi = {
    async getSubscriptionV2() {
      return makePlaySub({ productId: "school_ad_free", basePlanId: "yearly" });
    },
    async acknowledgeSubscription() {},
  };

  const res = await verifyPurchaseCore(
    { store, playApi },
    {
      callerUid: "owner-1",
      orgId: "org-1",
      purchaseToken: "tok-legacy-420",
      productId: "school_ad_free",
      packageName: "com.vivek.schoolreportcard",
    }
  );
  assert.equal(res.orgPlan.planId, "unnati");
  assert.equal(res.orgPlan.state, "ACTIVE_PAID");
  assert.equal(res.orgPlan.overLimit, false);
});

test("verifyPurchase: sets overLimit true when activeChildCount > plan cap while preserving ACTIVE_PAID", async () => {
  const store = createInMemoryStore({
    owners: new Set(["org-1:owner-1"]),
    activeCounts: new Map([["org-1", 340]]),
  });
  const playApi = {
    async getSubscriptionV2() {
      return makePlaySub({ productId: "school_plan_vikas", basePlanId: "monthly" });
    },
    async acknowledgeSubscription() {},
  };

  const res = await verifyPurchaseCore(
    { store, playApi },
    {
      callerUid: "owner-1",
      orgId: "org-1",
      purchaseToken: "tok-vikas-over",
      productId: "school_plan_vikas",
      packageName: "com.vivek.schoolreportcard",
    }
  );
  assert.equal(res.orgPlan.planId, "vikas");
  assert.equal(res.orgPlan.state, "ACTIVE_PAID");
  assert.equal(res.orgPlan.overLimit, true);
});

test("verifyPurchase: rejects non-owner, wrong packageName, obfuscated org mismatch, and pending payment", async () => {
  const store = createInMemoryStore({ owners: new Set(["org-1:owner-1"]) });
  const playApiNever = {
    async getSubscriptionV2() {
      throw new Error("Play API must not be called");
    },
    async acknowledgeSubscription() {},
  };

  await assert.rejects(
    () =>
      verifyPurchaseCore(
        { store, playApi: playApiNever },
        {
          callerUid: "teacher-2",
          orgId: "org-1",
          purchaseToken: "tok-1",
          productId: "school_plan_vikas",
          packageName: "com.vivek.schoolreportcard",
        }
      ),
    (err) => err instanceof DomainFunctionError && err.code === "permission-denied"
  );

  await assert.rejects(
    () =>
      verifyPurchaseCore(
        { store, playApi: playApiNever },
        {
          callerUid: "owner-1",
          orgId: "org-1",
          purchaseToken: "tok-1",
          productId: "school_plan_vikas",
          packageName: "com.vivek.schoolreportcard",
          requestedPackageName: "com.evil.clone",
        }
      ),
    (err) => err instanceof DomainFunctionError && err.code === "invalid-argument"
  );

  await assert.rejects(
    () =>
      verifyPurchaseCore(
        {
          store,
          playApi: {
            async getSubscriptionV2() {
              return makePlaySub({ obfuscatedOrgId: "org-other" });
            },
            async acknowledgeSubscription() {},
          },
        },
        {
          callerUid: "owner-1",
          orgId: "org-1",
          purchaseToken: "tok-mismatch",
          productId: "school_plan_vikas",
          packageName: "com.vivek.schoolreportcard",
        }
      ),
    (err) => err instanceof DomainFunctionError && err.code === "permission-denied"
  );

  await assert.rejects(
    () =>
      verifyPurchaseCore(
        {
          store,
          playApi: {
            async getSubscriptionV2() {
              return makePlaySub({
                productId: "school_plan_vikas",
                state: "SUBSCRIPTION_STATE_PENDING",
              });
            },
            async acknowledgeSubscription() {},
          },
        },
        {
          callerUid: "owner-1",
          orgId: "org-1",
          purchaseToken: "tok-pending",
          productId: "school_plan_vikas",
          packageName: "com.vivek.schoolreportcard",
        }
      ),
    (err) => err instanceof DomainFunctionError && err.code === "failed-precondition"
  );
  assert.equal(store.orgPlans.has("org-1"), false);
});

test("verifyPurchase: prevents token replay across orgs & cleanly replaces old lock on upgrade", async () => {
  const store = createInMemoryStore({
    owners: new Set(["org-1:owner-1", "org-2:owner-2"]),
  });
  let subResp = makePlaySub({
    productId: "school_plan_vikas",
    obfuscatedOrgId: undefined,
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
  });
  const playApi = {
    async getSubscriptionV2() {
      return subResp;
    },
    async acknowledgeSubscription() {},
  };

  await verifyPurchaseCore(
    { store, playApi },
    {
      callerUid: "owner-1",
      orgId: "org-1",
      purchaseToken: "tok-vikas-1",
      productId: "school_plan_vikas",
      packageName: "com.vivek.schoolreportcard",
    }
  );

  await assert.rejects(
    () =>
      verifyPurchaseCore(
        { store, playApi },
        {
          callerUid: "owner-2",
          orgId: "org-2",
          purchaseToken: "tok-vikas-1",
          productId: "school_plan_vikas",
          packageName: "com.vivek.schoolreportcard",
        }
      ),
    (err) => err instanceof DomainFunctionError && err.code === "already-exists"
  );

  // Upgrade org-1 to UNNATI with linkedPurchaseToken = tok-vikas-1
  subResp = makePlaySub({
    productId: "school_plan_unnati",
    basePlanId: "yearly",
    obfuscatedOrgId: "org-1",
    linkedPurchaseToken: "tok-vikas-1",
    latestOrderId: "GPA.UPGRADE.2",
  });
  const upgraded = await verifyPurchaseCore(
    { store, playApi },
    {
      callerUid: "owner-1",
      orgId: "org-1",
      purchaseToken: "tok-unnati-2",
      productId: "school_plan_unnati",
      packageName: "com.vivek.schoolreportcard",
    }
  );
  assert.equal(upgraded.orgPlan.planId, "unnati");
  assert.equal(store.locks.get(hashPurchaseToken("tok-vikas-1")).status, "replaced");
  assert.equal(store.locks.get(hashPurchaseToken("tok-unnati-2")).status, "active");
});

test("RTDN lifecycle: renewal, deferred downgrade, grace, on_hold, expiry, revocation, and unknown type safety", async () => {
  const token = "tok-lifecycle-1";
  const tokenHash = hashPurchaseToken(token);
  const store = createInMemoryStore({
    owners: new Set(["org-1:owner-1"]),
    activeCounts: new Map([["org-1", 320]]),
    locks: new Map([
      [
        tokenHash,
        {
          orgId: "org-1",
          productId: "school_plan_unnati",
          plan: "monthly",
          planId: "unnati",
          ownerUid: "owner-1",
          status: "active",
          linkedAtMs: 1000,
          updatedAtMs: 1000,
        },
      ],
    ]),
  });

  const nowMs = Date.parse("2026-06-01T00:00:00Z");
  let nextResponse = makePlaySub({
    productId: "school_plan_unnati",
    state: "SUBSCRIPTION_STATE_ACTIVE",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
    autoRenewEnabled: true,
    expiryIso: "2026-07-01T00:00:00Z",
  });
  const playApi = {
    async getSubscriptionV2() {
      return nextResponse;
    },
    async acknowledgeSubscription() {},
  };

  // Unknown RTDN notification type must be safely ignored
  const unknownRes = await handleRtdnNotificationCore(
    { store, playApi },
    {
      packageName: "com.vivek.schoolreportcard",
      subscriptionNotification: {
        notificationType: 999,
        purchaseToken: token,
        subscriptionId: "school_plan_unnati",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(unknownRes.handled, false);
  assert.equal(unknownRes.reason, "unknown_notification_type");

  // 1. Renewal (type 2)
  let r = await handleRtdnNotificationCore(
    { store, playApi },
    {
      packageName: "com.vivek.schoolreportcard",
      subscriptionNotification: {
        notificationType: 2,
        purchaseToken: token,
        subscriptionId: "school_plan_unnati",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(r.handled, true);
  assert.equal(store.orgSubs.get("org-1").status, "active");
  assert.equal(store.orgPlans.get("org-1").state, "ACTIVE_PAID");
  assert.equal(store.orgPlans.get("org-1").planId, "unnati");
  assert.equal(store.orgPlans.get("org-1").overLimit, false);

  // 2. Grace period (type 6) -> EXPIRED_GRACE
  nextResponse = makePlaySub({
    productId: "school_plan_unnati",
    state: "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
  });
  await handleRtdnNotificationCore(
    { store, playApi },
    {
      subscriptionNotification: {
        notificationType: 6,
        purchaseToken: token,
        subscriptionId: "school_plan_unnati",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(store.orgSubs.get("org-1").status, "grace");
  assert.equal(store.orgPlans.get("org-1").state, "EXPIRED_GRACE");

  // 3. Account hold (type 5) -> EXPIRED_GRACE
  nextResponse = makePlaySub({
    productId: "school_plan_unnati",
    state: "SUBSCRIPTION_STATE_ON_HOLD",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
  });
  await handleRtdnNotificationCore(
    { store, playApi },
    {
      subscriptionNotification: {
        notificationType: 5,
        purchaseToken: token,
        subscriptionId: "school_plan_unnati",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(store.orgSubs.get("org-1").status, "on_hold");
  assert.equal(store.orgPlans.get("org-1").state, "EXPIRED_GRACE");

  // 4. Deferred downgrade activated on new token (vikas while activeCount = 320 -> overLimit = true)
  const downgradedToken = "tok-downgraded-2";
  nextResponse = makePlaySub({
    productId: "school_plan_vikas",
    state: "SUBSCRIPTION_STATE_ACTIVE",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
    linkedPurchaseToken: token,
  });
  r = await handleRtdnNotificationCore(
    { store, playApi },
    {
      subscriptionNotification: {
        notificationType: 2,
        purchaseToken: downgradedToken,
        subscriptionId: "school_plan_vikas",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs + 5000
  );
  assert.equal(r.handled, true);
  assert.equal(store.orgPlans.get("org-1").planId, "vikas");
  assert.equal(store.orgPlans.get("org-1").state, "ACTIVE_PAID");
  assert.equal(store.orgPlans.get("org-1").overLimit, true);
  assert.equal(store.locks.get(tokenHash).status, "replaced");

  // 5. Expiry (type 13) -> EXPIRED (back to starter 200 cap)
  nextResponse = makePlaySub({
    productId: "school_plan_vikas",
    state: "SUBSCRIPTION_STATE_EXPIRED",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
    autoRenewEnabled: false,
    expiryIso: "2026-05-01T00:00:00Z",
  });
  await handleRtdnNotificationCore(
    { store, playApi },
    {
      subscriptionNotification: {
        notificationType: 13,
        purchaseToken: downgradedToken,
        subscriptionId: "school_plan_vikas",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(store.orgSubs.get("org-1").status, "expired");
  assert.equal(store.orgPlans.get("org-1").state, "EXPIRED");
  assert.equal(store.orgPlans.get("org-1").planId, "aarambh");

  // 6. Refund / revocation (type 12) -> EXPIRED & revoked immediately
  nextResponse = makePlaySub({
    productId: "school_plan_vikas",
    state: "SUBSCRIPTION_STATE_REVOKED",
    ack: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    basePlanId: "monthly",
    autoRenewEnabled: false,
  });
  await handleRtdnNotificationCore(
    { store, playApi },
    {
      subscriptionNotification: {
        notificationType: 12,
        purchaseToken: downgradedToken,
        subscriptionId: "school_plan_vikas",
      },
    },
    "com.vivek.schoolreportcard",
    nowMs
  );
  assert.equal(store.orgSubs.get("org-1").status, "revoked");
  assert.equal(store.orgPlans.get("org-1").state, "EXPIRED");
});
