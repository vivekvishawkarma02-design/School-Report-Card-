import * as admin from "firebase-admin";
import { getFirestore } from "firebase-admin/firestore";
import { setGlobalOptions } from "firebase-functions/v2";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import * as logger from "firebase-functions/logger";
import {
  AdMobSsvStore,
  createRewardedAdNonceCore,
  processAdMobSsvCallbackCore,
  RewardedNonceRecord,
  ServerMemberRewardState,
} from "./admobSsvLogic";
import { fetchGoogleAdMobVerifierKeys, GooglePlayDeveloperApiClient } from "./playApiClient";
import {
  DomainFunctionError,
  handleRtdnNotificationCore,
  OrgPlanCurrentRecord,
  OrgSubscriptionRecord,
  PlayRtdnPayload,
  PurchaseLockRecord,
  SubscriptionDataStore,
  verifyPurchaseCore,
} from "./subscriptionLogic";
import {
  registerParentSuiteAccessCore,
  SuiteSyncDataStore,
  verifyOnlineFeeGatewayIntentCore,
} from "./suiteSyncLogic";

admin.initializeApp();
const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954";
const db = getFirestore(admin.app(), FIRESTORE_DATABASE_ID);

const REGION = "asia-south1";
const RTDN_TOPIC = "play-billing-rtdn";
const DEFAULT_PACKAGE_NAME =
  process.env.ANDROID_PACKAGE_NAME || "com.vivek.schoolreportcard";

setGlobalOptions({
  region: REGION,
  maxInstances: 10,
});

function toFirestoreSubscriptionPayload(sub: OrgSubscriptionRecord): Record<string, unknown> {
  return {
    status: sub.status,
    plan: sub.plan,
    expiresAt: sub.expiresAtMs !== null ? admin.firestore.Timestamp.fromMillis(sub.expiresAtMs) : null,
    autoRenewing: sub.autoRenewing,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    purchaseTokenHash: sub.purchaseTokenHash,
  };
}

function toFirestoreOrgPlanPayload(plan: OrgPlanCurrentRecord): Record<string, unknown> {
  return {
    planId: plan.planId,
    state: plan.state,
    basePlanId: plan.basePlanId,
    productId: plan.productId,
    expiryTimeMs: plan.expiryTimeMs,
    autoRenewing: plan.autoRenewing,
    purchaseTokenHash: plan.purchaseTokenHash,
    verifiedAtMs: plan.verifiedAtMs,
    latestOrderId: plan.latestOrderId,
    overLimit: plan.overLimit,
  };
}

function createFirestoreSubscriptionStore(): SubscriptionDataStore {
  return {
    async isActiveOrgOwner(orgId: string, uid: string): Promise<boolean> {
      const snap = await db.doc(`organisations/${orgId}/members/${uid}`).get();
      if (!snap.exists) return false;
      const data = snap.data() || {};
      const role = String(data.role || data.orgRole || "").trim().toUpperCase();
      const status = String(data.status || "").trim().toLowerCase();
      return role === "OWNER" && status === "active";
    },

    async countOrgActiveChildren(orgId: string): Promise<number> {
      const orgSnap = await db.doc(`organisations/${orgId}`).get();
      const settings = (orgSnap.data()?.settings || {}) as Record<string, unknown>;
      const currentSession = typeof settings.currentSession === "string"
        ? settings.currentSession.trim()
        : "";
      const schoolsSnap = await db.collection(`organisations/${orgId}/schools`).get();
      if (schoolsSnap.empty) return 0;

      const counts = await Promise.all(
        schoolsSnap.docs.map(async (schoolDoc) => {
          let query: admin.firestore.Query = schoolDoc.ref
            .collection("students")
            .where("status", "==", "ACTIVE");
          if (currentSession) {
            query = query.where("session", "==", currentSession);
          }
          const agg = await query.count().get();
          return Number(agg.data().count || 0);
        })
      );
      return counts.reduce((sum, n) => sum + Math.max(0, n), 0);
    },

    async getPurchaseLock(tokenHash: string): Promise<PurchaseLockRecord | null> {
      const snap = await db.doc(`subscriptionPurchaseLocks/${tokenHash}`).get();
      if (!snap.exists) return null;
      const data = snap.data() || {};
      return {
        orgId: String(data.orgId || ""),
        productId: String(data.productId || ""),
        plan: String(data.plan || ""),
        planId: String(data.planId || ""),
        ownerUid: String(data.ownerUid || ""),
        status: data.status === "replaced" ? "replaced" : "active",
        replacedByTokenHash: data.replacedByTokenHash ? String(data.replacedByTokenHash) : undefined,
        linkedAtMs: Number(data.linkedAtMs || 0),
        updatedAtMs: Number(data.updatedAtMs || 0),
      };
    },

    async savePurchaseLockAndOrgSubscription(params): Promise<{ conflictOrgId?: string }> {
      const lockRef = db.doc(`subscriptionPurchaseLocks/${params.tokenHash}`);
      const linkedRef = params.linkedTokenHash && params.linkedTokenHash !== params.tokenHash
        ? db.doc(`subscriptionPurchaseLocks/${params.linkedTokenHash}`)
        : null;
      const orgRef = db.doc(`organisations/${params.orgId}`);
      const planDocRef = db.doc(`organisations/${params.orgId}/subscription/current`);

      return db.runTransaction(async (tx) => {
        const existingLock = await tx.get(lockRef);
        if (existingLock.exists) {
          const lockedOrgId = String(existingLock.data()?.orgId || "");
          if (lockedOrgId && lockedOrgId !== params.orgId) {
            return { conflictOrgId: lockedOrgId };
          }
        }
        const existingLinked = linkedRef ? await tx.get(linkedRef) : null;
        if (existingLinked?.exists) {
          const linkedOrgId = String(existingLinked.data()?.orgId || "");
          if (linkedOrgId && linkedOrgId !== params.orgId) {
            return { conflictOrgId: linkedOrgId };
          }
        }

        const existingPlanSnap = await tx.get(planDocRef);
        const prevHash = existingPlanSnap.exists
          ? String(existingPlanSnap.data()?.purchaseTokenHash || "").trim()
          : "";
        const prevRef =
          prevHash && prevHash !== params.tokenHash && prevHash !== params.linkedTokenHash
            ? db.doc(`subscriptionPurchaseLocks/${prevHash}`)
            : null;
        const existingPrev = prevRef ? await tx.get(prevRef) : null;

        const nowMs = params.subscription.updatedAtMs;
        tx.set(
          lockRef,
          {
            orgId: params.orgId,
            productId: params.productId,
            plan: params.subscription.plan,
            planId: params.orgPlan.planId,
            ownerUid: params.ownerUid,
            status: "active",
            linkedAtMs: existingLock.exists ? existingLock.data()?.linkedAtMs ?? nowMs : nowMs,
            updatedAtMs: nowMs,
          },
          { merge: true }
        );
        if (linkedRef) {
          tx.set(
            linkedRef,
            {
              orgId: params.orgId,
              status: "replaced",
              replacedByTokenHash: params.tokenHash,
              updatedAtMs: nowMs,
            },
            { merge: true }
          );
        }
        if (prevRef && existingPrev?.exists && String(existingPrev.data()?.orgId || "") === params.orgId) {
          tx.set(
            prevRef,
            {
              status: "replaced",
              replacedByTokenHash: params.tokenHash,
              updatedAtMs: nowMs,
            },
            { merge: true }
          );
        }

        tx.set(planDocRef, toFirestoreOrgPlanPayload(params.orgPlan), { merge: true });
        tx.set(
          orgRef,
          { subscription: toFirestoreSubscriptionPayload(params.subscription) },
          { merge: true }
        );
        return {};
      });
    },

    async updateOrgSubscriptionOnly(
      orgId: string,
      subscription: OrgSubscriptionRecord,
      orgPlan: OrgPlanCurrentRecord,
      linkedTokenHash?: string | null
    ): Promise<void> {
      const orgRef = db.doc(`organisations/${orgId}`);
      const planDocRef = db.doc(`organisations/${orgId}/subscription/current`);
      const batch = db.batch();
      batch.set(planDocRef, toFirestoreOrgPlanPayload(orgPlan), { merge: true });
      batch.set(orgRef, { subscription: toFirestoreSubscriptionPayload(subscription) }, { merge: true });
      if (linkedTokenHash && linkedTokenHash !== subscription.purchaseTokenHash) {
        const linkedRef = db.doc(`subscriptionPurchaseLocks/${linkedTokenHash}`);
        batch.set(
          linkedRef,
          {
            status: "replaced",
            replacedByTokenHash: subscription.purchaseTokenHash,
            updatedAtMs: subscription.updatedAtMs,
          },
          { merge: true }
        );
      }
      await batch.commit();
    },
  };
}

function createFirestoreAdMobSsvStore(): AdMobSsvStore {
  return {
    async isActiveOrgMember(orgId: string, uid: string): Promise<boolean> {
      const snap = await db.doc(`organisations/${orgId}/members/${uid}`).get();
      if (!snap.exists) return false;
      const data = snap.data() || {};
      return String(data.status || "").trim().toLowerCase() === "active";
    },

    async saveNonce(record: RewardedNonceRecord): Promise<void> {
      await db.doc(`rewardedAdNonces/${record.nonce}`).set(record);
    },

    async consumeNonceAndApplyReward(params) {
      const nonceRef = db.doc(`rewardedAdNonces/${params.nonce}`);
      const txRef = db.doc(`rewardedAdTransactions/${params.transactionIdHash}`);

      return db.runTransaction(async (tx) => {
        const existingTx = await tx.get(txRef);
        if (existingTx.exists) {
          return { status: "duplicate_transaction" as const };
        }

        const nonceSnap = await tx.get(nonceRef);
        if (!nonceSnap.exists) {
          return { status: "invalid_or_expired_nonce" as const };
        }
        const nonceData = nonceSnap.data() as RewardedNonceRecord;
        if (nonceData.used || params.nowMs > nonceData.expiresAtMs) {
          return { status: "invalid_or_expired_nonce" as const };
        }

        const memberRef = db.doc(`organisations/${nonceData.orgId}/members/${nonceData.uid}`);
        const memberSnap = await tx.get(memberRef);
        if (
          !memberSnap.exists ||
          String(memberSnap.data()?.status || "").trim().toLowerCase() !== "active"
        ) {
          return { status: "invalid_or_expired_nonce" as const };
        }

        const memberData = memberSnap.data() || {};
        const adFreeUntilTs = memberData.adFreeUntil instanceof admin.firestore.Timestamp ? memberData.adFreeUntil : undefined;
        const win = (memberData.adsWatchedWindow || {}) as Record<string, unknown>;
        const winStartTs = win.windowStartAt instanceof admin.firestore.Timestamp ? win.windowStartAt : undefined;
        const lastRewTs = win.lastRewardedAt instanceof admin.firestore.Timestamp ? win.lastRewardedAt : undefined;

        const current: ServerMemberRewardState = {
          adFreeUntilMs: adFreeUntilTs ? adFreeUntilTs.toMillis() : 0,
          windowStartAtMs: winStartTs ? winStartTs.toMillis() : 0,
          countInWindow: Number(win.countInWindow || 0),
          dailyDateKey: String(win.dailyDateKey || ""),
          dailyCount: Number(win.dailyCount || 0),
          totalCount: Number(win.totalCount || 0),
          lastRewardedAtMs: lastRewTs ? lastRewTs.toMillis() : 0,
        };

        const next = params.computeNextState(current, params.nowMs);
        if (!next) {
          return { status: "cap_reached" as const };
        }

        tx.update(nonceRef, { used: true, usedAtMs: params.nowMs });
        tx.set(txRef, {
          orgId: nonceData.orgId,
          uid: nonceData.uid,
          recordedAtMs: params.nowMs,
        });
        tx.set(
          memberRef,
          {
            adFreeUntil: admin.firestore.Timestamp.fromMillis(next.adFreeUntilMs),
            adsWatchedWindow: {
              windowStartAt: admin.firestore.Timestamp.fromMillis(next.windowStartAtMs),
              countInWindow: next.countInWindow,
              dailyDateKey: next.dailyDateKey,
              dailyCount: next.dailyCount,
              totalCount: next.totalCount,
              lastRewardedAt: admin.firestore.FieldValue.serverTimestamp(),
              verifiedByServer: true,
            },
          },
          { merge: true }
        );
        return { status: "applied" as const, updated: next };
      });
    },
  };
}

function mapErrorToHttps(err: unknown): HttpsError {
  if (err instanceof HttpsError) return err;
  if (err instanceof DomainFunctionError) {
    return new HttpsError(err.code, err.message);
  }
  return new HttpsError("internal", "Unexpected server error.");
}

/**
 * Callable Function (asia-south1): verifyPurchase
 * Verifies a Google Play Set C (or legacy `school_ad_free`) purchase token for the caller's organisation.
 * - Verifies caller is active OWNER of `orgId`.
 * - Calls Google Play Developer API v3 (`subscriptionsv2.get`).
 * - Prevents double-claiming one purchase across two organisations.
 * - Acknowledges purchase on Play and writes `organisations/{orgId}/subscription/current`
 *   + mirrors `organisations/{orgId}.subscription` via Admin SDK.
 */
export const verifyPurchase = onCall({ region: REGION }, async (request) => {
  try {
    const callerUid = request.auth?.uid || "";
    const data = (request.data || {}) as Record<string, unknown>;
    const orgId = typeof data.orgId === "string" ? data.orgId : "";
    const purchaseToken = typeof data.purchaseToken === "string" ? data.purchaseToken : "";
    const productId = typeof data.productId === "string" ? data.productId : undefined;
    const basePlanId = typeof data.basePlanId === "string" ? data.basePlanId : undefined;
    const requestedPackageName = typeof data.packageName === "string" ? data.packageName : undefined;

    const playApi = new GooglePlayDeveloperApiClient(process.env.PLAY_SERVICE_ACCOUNT_JSON);
    const store = createFirestoreSubscriptionStore();

    const result = await verifyPurchaseCore(
      { store, playApi },
      {
        callerUid,
        orgId,
        purchaseToken,
        productId,
        basePlanId,
        packageName: DEFAULT_PACKAGE_NAME,
        requestedPackageName,
      }
    );

    return {
      status: result.subscription.status,
      plan: result.subscription.plan,
      planId: result.orgPlan.planId,
      state: result.orgPlan.state,
      productId: result.orgPlan.productId,
      basePlanId: result.orgPlan.basePlanId,
      expiresAtMs: result.subscription.expiresAtMs,
      expiryTimeMs: result.orgPlan.expiryTimeMs,
      autoRenewing: result.subscription.autoRenewing,
      updatedAtMs: result.subscription.updatedAtMs,
      verifiedAtMs: result.orgPlan.verifiedAtMs,
      latestOrderId: result.orgPlan.latestOrderId,
      overLimit: result.orgPlan.overLimit,
      purchaseTokenHash: result.subscription.purchaseTokenHash,
      acknowledged: result.acknowledged,
    };
  } catch (err) {
    logger.error("verifyPurchase failed", {
      code: err instanceof DomainFunctionError ? err.code : "internal",
      message: err instanceof Error ? err.message : String(err),
    });
    throw mapErrorToHttps(err);
  }
});

/**
 * Pub/Sub-triggered Function (asia-south1): handlePlayRtdn
 * Receives Google Play Real-Time Developer Notifications on topic `play-billing-rtdn`
 * and updates `organisations/{orgId}/subscription/current` + `organisations/{orgId}.subscription`
 * for renewals, upgrades, downgrades, cancellations, grace period, account hold, expiry, and revocations.
 */
export const handlePlayRtdn = onMessagePublished(
  { topic: RTDN_TOPIC, region: REGION },
  async (event) => {
    try {
      const rawData = event.data.message.data;
      if (typeof rawData !== "string" || !rawData.trim()) {
        logger.warn("handlePlayRtdn ignored empty or non-string message data");
        return;
      }
      let payload: PlayRtdnPayload;
      try {
        const decoded = Buffer.from(rawData, "base64").toString("utf8");
        payload = JSON.parse(decoded) as PlayRtdnPayload;
      } catch (parseErr) {
        logger.warn("handlePlayRtdn ignored malformed JSON payload", {
          message: parseErr instanceof Error ? parseErr.message : String(parseErr),
        });
        return;
      }

      const playApi = new GooglePlayDeveloperApiClient(process.env.PLAY_SERVICE_ACCOUNT_JSON);
      const store = createFirestoreSubscriptionStore();
      const outcome = await handleRtdnNotificationCore(
        { store, playApi },
        payload,
        DEFAULT_PACKAGE_NAME
      );
      logger.info("handlePlayRtdn processed", {
        handled: outcome.handled,
        reason: outcome.reason,
        orgId: outcome.orgId || "",
        planId: outcome.orgPlan?.planId || "",
        state: outcome.orgPlan?.state || "",
        status: outcome.subscription?.status || "",
      });
    } catch (err) {
      logger.error("handlePlayRtdn failed", {
        message: err instanceof Error ? err.message : String(err),
      });
      throw err;
    }
  }
);

/**
 * Callable Function (asia-south1): createRewardedAdNonce
 * Issues an opaque, zero-PII single-use nonce for AdMob Rewarded SSV `custom_data`.
 */
export const createRewardedAdNonce = onCall({ region: REGION }, async (request) => {
  try {
    const callerUid = request.auth?.uid || "";
    const data = (request.data || {}) as Record<string, unknown>;
    const orgId = typeof data.orgId === "string" ? data.orgId : "";
    const store = createFirestoreAdMobSsvStore();
    return await createRewardedAdNonceCore(store, { callerUid, orgId });
  } catch (err) {
    throw mapErrorToHttps(err);
  }
});

/**
 * HTTPS Endpoint (asia-south1): admobRewardedSsv
 * AdMob Server-Side Verification (SSV) callback endpoint.
 * Verifies Google's ECDSA-SHA256 signature, deduplicates transaction_id, and applies
 * the 1-4 rewarded ad-free ladder (max 8/day) authoritatively on the member document.
 */
export const admobRewardedSsv = onRequest({ region: REGION }, async (req, res) => {
  try {
    const rawUrl = req.originalUrl || req.url || "";
    const qIdx = rawUrl.indexOf("?");
    const rawQuery = qIdx >= 0 ? rawUrl.slice(qIdx + 1) : "";

    const store = createFirestoreAdMobSsvStore();
      const outcome = await processAdMobSsvCallbackCore(
      {
        store,
        getPublicKeys: fetchGoogleAdMobVerifierKeys,
      },
      rawQuery
    );
    res.status(outcome.httpStatus).json({ ok: outcome.httpStatus === 200, outcome: outcome.outcome });
  } catch (err) {
    logger.error("admobRewardedSsv failed", {
      message: err instanceof Error ? err.message : String(err),
    });
    res.status(500).json({ ok: false, outcome: "internal_error" });
  }
});

function createFirestoreSuiteSyncStore(): SuiteSyncDataStore {
  return {
    async isActiveOrgMember(orgId: string, uid: string): Promise<boolean> {
      const snap = await db.doc(`organisations/${orgId}/members/${uid}`).get();
      return snap.exists && String(snap.data()?.status || "").toLowerCase() === "active";
    },
    async isActiveOrgOwner(orgId: string, uid: string): Promise<boolean> {
      const snap = await db.doc(`organisations/${orgId}/members/${uid}`).get();
      if (!snap.exists) return false;
      const d = snap.data() || {};
      const role = String(d.role || d.orgRole || "").trim().toUpperCase();
      return role === "OWNER" && String(d.status || "").trim().toLowerCase() === "active";
    },
    async hasLinkedGuardianChild(orgId: string, uid: string): Promise<boolean> {
      const nowMs = Date.now();
      const snap = await db
        .collection(`organisations/${orgId}/childSummaries`)
        .where("guardianUids", "array-contains", uid)
        .limit(10)
        .get();
      return snap.docs.some((doc) => {
        const d = doc.data() || {};
        const status = String(d.status || "").toUpperCase();
        const readOnlyUntilMs = Number(d.readOnlyUntilMs || 0);
        return status === "ACTIVE" || (status === "LEFT" && readOnlyUntilMs >= nowMs);
      });
    },
    async hasLinkedGuardianStudent(orgId: string, uid: string, studentId: string): Promise<boolean> {
      const nowMs = Date.now();
      const snap = await db.doc(`organisations/${orgId}/childSummaries/${studentId}`).get();
      if (!snap.exists) return false;
      const d = snap.data() || {};
      const guardianUids = Array.isArray(d.guardianUids) ? d.guardianUids : [];
      if (!guardianUids.includes(uid)) return false;
      const status = String(d.status || "").toUpperCase();
      const readOnlyUntilMs = Number(d.readOnlyUntilMs || 0);
      return status === "ACTIVE" || (status === "LEFT" && readOnlyUntilMs >= nowMs);
    },
    async upsertGuardianLink(orgId: string, uid: string): Promise<void> {
      await db.doc(`organisations/${orgId}/guardianLinks/${uid}`).set(
        {
          uid,
          orgId,
          active: true,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    },
    async saveGatewayIntent(params): Promise<void> {
      // Write to dedicated feePaymentIntents collection instead of colliding with C8 cashBookAuditLogs schema.
      const ref = db.doc(`organisations/${params.orgId}/feePaymentIntents/${params.referenceId}`);
      await db.runTransaction(async (tx) => {
        const existing = await tx.get(ref);
        if (existing.exists) {
          throw new DomainFunctionError("already-exists", "Payment reference already recorded.");
        }
        tx.set(ref, {
          orgId: params.orgId,
          studentId: params.studentId,
          referenceId: params.referenceId,
          amountPaise: params.amountPaise,
          payerUid: params.payerUid,
          upiUri: params.upiUri,
          recordedAtMs: params.recordedAtMs,
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      });
    },
  };
}

export const registerParentSuiteAccess = onCall({ region: REGION }, async (request) => {
  try {
    const callerUid = request.auth?.uid || "";
    const data = (request.data || {}) as Record<string, unknown>;
    const orgId = typeof data.orgId === "string" ? data.orgId : "";
    return await registerParentSuiteAccessCore(createFirestoreSuiteSyncStore(), {
      callerUid,
      orgId,
    });
  } catch (err) {
    throw mapErrorToHttps(err);
  }
});

export const verifyOnlineFeeGatewayIntent = onCall({ region: REGION }, async (request) => {
  try {
    const callerUid = request.auth?.uid || "";
    const data = (request.data || {}) as Record<string, unknown>;
    return await verifyOnlineFeeGatewayIntentCore(createFirestoreSuiteSyncStore(), {
      callerUid,
      orgId: typeof data.orgId === "string" ? data.orgId : "",
      studentId: typeof data.studentId === "string" ? data.studentId : "",
      referenceId: typeof data.referenceId === "string" ? data.referenceId : "",
      amountPaise: Number(data.amountPaise || 0),
      upiUri: typeof data.upiUri === "string" ? data.upiUri : "",
    });
  } catch (err) {
    throw mapErrorToHttps(err);
  }
});
