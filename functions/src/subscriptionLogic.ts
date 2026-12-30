import { createHash } from "crypto";

export const LEGACY_PRODUCT_AD_FREE = "school_ad_free";
export const SUBSCRIPTION_PRODUCT_ID = LEGACY_PRODUCT_AD_FREE;
export const ALLOWED_BASE_PLANS = new Set(["monthly", "yearly"]);

/**
 * Single Source of Truth mapping Play subscription productId -> Set C planId.
 * Must stay 1:1 aligned with `BillingConstants.PRODUCT_ID_TO_PLAN_ID` in Android (`BillingModels.kt`).
 */
export const PRODUCT_ID_TO_PLAN_ID: Readonly<Record<string, string>> = Object.freeze({
  school_plan_vikas: "vikas",
  school_plan_unnati: "unnati",
  school_plan_shikhar: "shikhar",
  school_plan_aseem: "aseem",
});

export const PAID_SUBSCRIPTION_PRODUCT_IDS: readonly string[] = Object.freeze(
  Object.keys(PRODUCT_ID_TO_PLAN_ID)
);

export const ALL_RECOGNIZED_PRODUCT_IDS: ReadonlySet<string> = new Set([
  ...PAID_SUBSCRIPTION_PRODUCT_IDS,
  LEGACY_PRODUCT_AD_FREE,
]);

export const PLAN_ID_CAPACITY: Readonly<Record<string, number>> = Object.freeze({
  aarambh: 200,
  vikas: 300,
  unnati: 500,
  shikhar: 1000,
  aseem: 3000,
});

export const KNOWN_RTDN_NOTIFICATION_TYPES: ReadonlySet<number> = new Set([
  1,  // SUBSCRIPTION_RECOVERED
  2,  // SUBSCRIPTION_RENEWED
  3,  // SUBSCRIPTION_CANCELED
  4,  // SUBSCRIPTION_PURCHASED
  5,  // SUBSCRIPTION_ON_HOLD
  6,  // SUBSCRIPTION_IN_GRACE_PERIOD
  7,  // SUBSCRIPTION_RESTARTED
  8,  // SUBSCRIPTION_PRICE_CHANGE_CONFIRMED
  9,  // SUBSCRIPTION_DEFERRED
  10, // SUBSCRIPTION_PAUSED
  11, // SUBSCRIPTION_PAUSE_SCHEDULE_CHANGED
  12, // SUBSCRIPTION_REVOKED
  13, // SUBSCRIPTION_EXPIRED
  20, // SUBSCRIPTION_PENDING_PURCHASE_CANCELED
]);

export type OrgSubscriptionStatusWire =
  | "none"
  | "active"
  | "grace"
  | "on_hold"
  | "cancelled_active"
  | "expired"
  | "revoked";

export type OrgPlanStateWire =
  | "ACTIVE_PAID"
  | "EXPIRED_GRACE"
  | "EXPIRED"
  | "FREE";

export interface OrgSubscriptionRecord {
  status: OrgSubscriptionStatusWire;
  plan: string;
  expiresAtMs: number | null;
  autoRenewing: boolean;
  updatedAtMs: number;
  purchaseTokenHash: string;
}

export interface OrgPlanCurrentRecord {
  planId: string;
  state: OrgPlanStateWire;
  basePlanId: string;
  productId: string;
  expiryTimeMs: number | null;
  autoRenewing: boolean;
  purchaseTokenHash: string;
  verifiedAtMs: number;
  latestOrderId: string;
  overLimit: boolean;
}

export interface PlaySubscriptionLineItem {
  productId?: string;
  expiryTime?: string;
  autoRenewingPlan?: {
    autoRenewEnabled?: boolean;
  };
  offerDetails?: {
    basePlanId?: string;
    offerId?: string;
  };
}

export interface PlaySubscriptionV2Response {
  kind?: string;
  subscriptionState?: string;
  acknowledgementState?: string;
  latestOrderId?: string;
  linkedPurchaseToken?: string;
  externalAccountIdentifiers?: {
    obfuscatedExternalAccountId?: string;
    obfuscatedExternalProfileId?: string;
  };
  lineItems?: PlaySubscriptionLineItem[];
  canceledStateContext?: Record<string, unknown>;
}

export interface PlayDeveloperApiClient {
  getSubscriptionV2(packageName: string, purchaseToken: string): Promise<PlaySubscriptionV2Response>;
  acknowledgeSubscription(packageName: string, productId: string, purchaseToken: string): Promise<void>;
}

export interface PurchaseLockRecord {
  orgId: string;
  productId: string;
  plan: string;
  planId?: string;
  ownerUid: string;
  status?: "active" | "replaced";
  replacedByTokenHash?: string;
  linkedAtMs: number;
  updatedAtMs: number;
}

export interface SubscriptionDataStore {
  isActiveOrgOwner(orgId: string, uid: string): Promise<boolean>;
  countOrgActiveChildren(orgId: string): Promise<number>;
  getPurchaseLock(tokenHash: string): Promise<PurchaseLockRecord | null>;
  savePurchaseLockAndOrgSubscription(params: {
    tokenHash: string;
    linkedTokenHash?: string | null;
    orgId: string;
    ownerUid: string;
    productId: string;
    subscription: OrgSubscriptionRecord;
    orgPlan: OrgPlanCurrentRecord;
  }): Promise<{ conflictOrgId?: string }>;
  updateOrgSubscriptionOnly(
    orgId: string,
    subscription: OrgSubscriptionRecord,
    orgPlan: OrgPlanCurrentRecord,
    linkedTokenHash?: string | null
  ): Promise<void>;
}

export class DomainFunctionError extends Error {
  constructor(
    public readonly code:
      | "unauthenticated"
      | "permission-denied"
      | "invalid-argument"
      | "already-exists"
      | "failed-precondition"
      | "internal",
    message: string
  ) {
    super(message);
    this.name = "DomainFunctionError";
  }
}

export function hashPurchaseToken(purchaseToken: string): string {
  return createHash("sha256").update(purchaseToken.trim()).digest("hex");
}

function parseIsoMs(iso?: string): number | null {
  if (!iso || typeof iso !== "string") return null;
  const parsed = Date.parse(iso);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
}

export function resolvePlanIdForProduct(productId: string, activeChildCount: number): string {
  const clean = (productId || "").trim().toLowerCase();
  if (clean in PRODUCT_ID_TO_PLAN_ID) {
    return PRODUCT_ID_TO_PLAN_ID[clean];
  }
  if (clean === LEGACY_PRODUCT_AD_FREE) {
    const safeCount = Math.max(0, Number.isFinite(activeChildCount) ? activeChildCount : 0);
    if (safeCount <= PLAN_ID_CAPACITY.vikas) return "vikas";
    if (safeCount <= PLAN_ID_CAPACITY.unnati) return "unnati";
    if (safeCount <= PLAN_ID_CAPACITY.shikhar) return "shikhar";
    return "aseem";
  }
  return "aarambh";
}

export function extractSchoolSubscriptionLineItem(
  playSub: PlaySubscriptionV2Response,
  preferredProductId?: string
): PlaySubscriptionLineItem | null {
  const items = Array.isArray(playSub.lineItems) ? playSub.lineItems : [];
  if (preferredProductId) {
    const exact = items.find(
      (item) => (item.productId || "").trim() === preferredProductId.trim() &&
        ALL_RECOGNIZED_PRODUCT_IDS.has((item.productId || "").trim())
    );
    if (exact) return exact;
  }
  return (
    items.find((item) => {
      const pid = (item.productId || "").trim();
      return Boolean(pid && ALL_RECOGNIZED_PRODUCT_IDS.has(pid));
    }) ?? null
  );
}

export function mapPlaySubscriptionV2ToOrgSubscription(
  playSub: PlaySubscriptionV2Response,
  tokenHash: string,
  nowMs: number,
  fallbackPlan = "",
  preferredProductId = ""
): OrgSubscriptionRecord {
  const lineItem = extractSchoolSubscriptionLineItem(playSub, preferredProductId);
  const rawPlan = (lineItem?.offerDetails?.basePlanId || fallbackPlan || "").trim().toLowerCase();
  const plan = ALLOWED_BASE_PLANS.has(rawPlan) ? rawPlan : "";
  const expiresAtMs = parseIsoMs(lineItem?.expiryTime);
  const autoRenewing = Boolean(lineItem?.autoRenewingPlan?.autoRenewEnabled);
  const state = (playSub.subscriptionState || "").trim().toUpperCase();

  let status: OrgSubscriptionStatusWire;
  switch (state) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      if (autoRenewing) {
        status = "active";
      } else if (expiresAtMs !== null && expiresAtMs > nowMs) {
        status = "cancelled_active";
      } else {
        status = expiresAtMs !== null ? "expired" : "active";
      }
      break;
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      status = "grace";
      break;
    case "SUBSCRIPTION_STATE_ON_HOLD":
      status = "on_hold";
      break;
    case "SUBSCRIPTION_STATE_PAUSED":
      status = expiresAtMs !== null && expiresAtMs <= nowMs ? "expired" : "on_hold";
      break;
    case "SUBSCRIPTION_STATE_CANCELED":
      if (expiresAtMs !== null && expiresAtMs > nowMs) {
        status = "cancelled_active";
      } else {
        status = "expired";
      }
      break;
    case "SUBSCRIPTION_STATE_REVOKED":
      status = "revoked";
      break;
    case "SUBSCRIPTION_STATE_EXPIRED":
      status = "expired";
      break;
    case "SUBSCRIPTION_STATE_PENDING":
    default:
      status = "none";
      break;
  }

  return {
    status,
    plan,
    expiresAtMs,
    autoRenewing,
    updatedAtMs: nowMs,
    purchaseTokenHash: tokenHash,
  };
}

export function mapToOrgPlanCurrentRecord(params: {
  playSub: PlaySubscriptionV2Response;
  mappedSub: OrgSubscriptionRecord;
  productId: string;
  activeChildCount: number;
  verifiedAtMs: number;
}): OrgPlanCurrentRecord {
  const { playSub, mappedSub, productId, activeChildCount, verifiedAtMs } = params;
  const resolvedTierId = resolvePlanIdForProduct(productId, activeChildCount);

  let planState: OrgPlanStateWire;
  switch (mappedSub.status) {
    case "active":
    case "cancelled_active":
      planState = "ACTIVE_PAID";
      break;
    case "grace":
    case "on_hold":
      planState = "EXPIRED_GRACE";
      break;
    case "expired":
    case "revoked":
      planState = "EXPIRED";
      break;
    case "none":
    default:
      planState = "FREE";
      break;
  }

  const effectivePlanId =
    planState === "ACTIVE_PAID" || planState === "EXPIRED_GRACE"
      ? resolvedTierId
      : "aarambh";
  const capacity = PLAN_ID_CAPACITY[effectivePlanId] ?? PLAN_ID_CAPACITY.aarambh;

  return {
    planId: effectivePlanId,
    state: planState,
    basePlanId: mappedSub.plan,
    productId,
    expiryTimeMs: mappedSub.expiresAtMs,
    autoRenewing: mappedSub.autoRenewing,
    purchaseTokenHash: mappedSub.purchaseTokenHash,
    verifiedAtMs,
    latestOrderId: String(playSub.latestOrderId || "").trim(),
    overLimit: Math.max(0, activeChildCount) > capacity,
  };
}

export function shouldAcknowledgePlaySubscription(
  playSub: PlaySubscriptionV2Response,
  mappedStatus: OrgSubscriptionStatusWire
): boolean {
  const ack = (playSub.acknowledgementState || "").trim().toUpperCase();
  if (ack === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") return false;
  return (
    mappedStatus === "active" ||
    mappedStatus === "grace" ||
    mappedStatus === "on_hold" ||
    mappedStatus === "cancelled_active"
  );
}

export interface VerifyPurchaseInput {
  callerUid: string;
  orgId: string;
  purchaseToken: string;
  productId?: string;
  basePlanId?: string;
  packageName: string;
  requestedPackageName?: string;
  nowMs?: number;
}

export async function verifyPurchaseCore(
  deps: { store: SubscriptionDataStore; playApi: PlayDeveloperApiClient },
  input: VerifyPurchaseInput
): Promise<{
  subscription: OrgSubscriptionRecord;
  orgPlan: OrgPlanCurrentRecord;
  acknowledged: boolean;
}> {
  const callerUid = (input.callerUid || "").trim();
  const orgId = (input.orgId || "").trim();
  const purchaseToken = (input.purchaseToken || "").trim();
  const requestedProduct = (input.productId || "").trim();
  const requestedPkg = (input.requestedPackageName || "").trim();
  const nowMs = input.nowMs ?? Date.now();

  if (!callerUid) {
    throw new DomainFunctionError("unauthenticated", "Sign in before verifying a purchase.");
  }
  if (!orgId || !purchaseToken) {
    throw new DomainFunctionError("invalid-argument", "Organisation ID and purchase token are required.");
  }
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(orgId)) {
    throw new DomainFunctionError("invalid-argument", "Invalid organisation ID format.");
  }
  if (requestedPkg && requestedPkg !== input.packageName) {
    throw new DomainFunctionError("invalid-argument", "Invalid application package name.");
  }
  if (requestedProduct && !ALL_RECOGNIZED_PRODUCT_IDS.has(requestedProduct)) {
    throw new DomainFunctionError("invalid-argument", "Unsupported subscription product.");
  }

  // 1. Strictly enforce Organisation OWNER role
  const isOwner = await deps.store.isActiveOrgOwner(orgId, callerUid);
  if (!isOwner) {
    throw new DomainFunctionError(
      "permission-denied",
      "Only the active school organisation owner can verify or claim a school subscription."
    );
  }

  // 2. Check double-claim lock BEFORE calling Play API
  const tokenHash = hashPurchaseToken(purchaseToken);
  const existingLock = await deps.store.getPurchaseLock(tokenHash);
  if (existingLock && existingLock.orgId !== orgId) {
    throw new DomainFunctionError(
      "already-exists",
      "This Google Play subscription is already claimed by another organisation."
    );
  }

  // 3. Query Google Play Developer API v3 (subscriptionsv2.get)
  const playSub = await deps.playApi.getSubscriptionV2(input.packageName, purchaseToken);
  const lineItem = extractSchoolSubscriptionLineItem(playSub, requestedProduct);
  if (!lineItem || !lineItem.productId) {
    throw new DomainFunctionError(
      "invalid-argument",
      "Purchase does not contain a valid school subscription product."
    );
  }
  const actualProductId = lineItem.productId.trim();
  if (requestedProduct && requestedProduct !== actualProductId) {
    throw new DomainFunctionError(
      "invalid-argument",
      "Purchase product mismatch."
    );
  }

  // 4. Verify obfuscated account id matches this organisation (if set by BillingClient)
  const obfuscatedOrgId = (playSub.externalAccountIdentifiers?.obfuscatedExternalAccountId || "").trim();
  if (obfuscatedOrgId && obfuscatedOrgId !== orgId) {
    throw new DomainFunctionError(
      "permission-denied",
      "This purchase was created for another organisation and cannot be claimed here."
    );
  }

  // 5. Reject pending purchases without granting paid access
  const rawPlayState = (playSub.subscriptionState || "").trim().toUpperCase();
  if (rawPlayState === "SUBSCRIPTION_STATE_PENDING") {
    throw new DomainFunctionError(
      "failed-precondition",
      "Payment is still pending in Google Play."
    );
  }

  // 6. Check linkedPurchaseToken lock too (for plan upgrades / downgrades / resubscriptions)
  const linkedTokenHash = playSub.linkedPurchaseToken
    ? hashPurchaseToken(playSub.linkedPurchaseToken)
    : null;
  if (linkedTokenHash) {
    const linkedLock = await deps.store.getPurchaseLock(linkedTokenHash);
    if (linkedLock && linkedLock.orgId !== orgId) {
      throw new DomainFunctionError(
        "already-exists",
        "The original linked subscription belongs to another organisation."
      );
    }
  }

  // 7. Count org active children authoritatively on the server & map Plan + Subscription
  const activeChildCount = await deps.store.countOrgActiveChildren(orgId);
  const mapped = mapPlaySubscriptionV2ToOrgSubscription(
    playSub,
    tokenHash,
    nowMs,
    input.basePlanId || "",
    actualProductId
  );
  const orgPlan = mapToOrgPlanCurrentRecord({
    playSub,
    mappedSub: mapped,
    productId: actualProductId,
    activeChildCount,
    verifiedAtMs: nowMs,
  });

  // 8. Atomically claim lock, retire replaced lock, write subscription/current + mirror org.subscription
  const writeResult = await deps.store.savePurchaseLockAndOrgSubscription({
    tokenHash,
    linkedTokenHash,
    orgId,
    ownerUid: callerUid,
    productId: actualProductId,
    subscription: mapped,
    orgPlan,
  });
  if (writeResult.conflictOrgId && writeResult.conflictOrgId !== orgId) {
    throw new DomainFunctionError(
      "already-exists",
      "This Google Play subscription is already claimed by another organisation."
    );
  }

  // 9. Acknowledge purchase on Google Play if unacknowledged so Play does not auto-refund after 3 days
  let acknowledged = false;
  if (shouldAcknowledgePlaySubscription(playSub, mapped.status)) {
    await deps.playApi.acknowledgeSubscription(input.packageName, actualProductId, purchaseToken);
    acknowledged = true;
  }

  return { subscription: mapped, orgPlan, acknowledged };
}

export interface PlayRtdnPayload {
  version?: string;
  packageName?: string;
  eventTimeMillis?: string;
  testNotification?: { version?: string };
  subscriptionNotification?: {
    version?: string;
    notificationType?: number;
    purchaseToken?: string;
    subscriptionId?: string;
  };
}

/**
 * Handles Google Play Real-Time Developer Notifications (RTDN) via Pub/Sub.
 * Notification types (official Google Play enum):
 *  1=RECOVERED, 2=RENEWED, 3=CANCELED, 4=PURCHASED, 5=ON_HOLD, 6=IN_GRACE_PERIOD,
 *  7=RESTARTED, 8=PRICE_CHANGE_CONFIRMED, 9=DEFERRED, 10=PAUSED, 11=PAUSE_SCHEDULE_CHANGED,
 *  12=REVOKED (refund/revocation), 13=EXPIRED, 20=PENDING_PURCHASE_CANCELED
 */
export async function handleRtdnNotificationCore(
  deps: { store: SubscriptionDataStore; playApi: PlayDeveloperApiClient },
  payload: PlayRtdnPayload,
  defaultPackageName: string,
  nowMs = Date.now()
): Promise<{
  handled: boolean;
  reason: string;
  orgId?: string;
  subscription?: OrgSubscriptionRecord;
  orgPlan?: OrgPlanCurrentRecord;
  acknowledged?: boolean;
}> {
  if (payload.testNotification) {
    return { handled: false, reason: "test_notification" };
  }
  const subNotif = payload.subscriptionNotification;
  if (!subNotif || !subNotif.purchaseToken) {
    return { handled: false, reason: "missing_subscription_notification" };
  }
  if (
    typeof subNotif.notificationType === "number" &&
    !KNOWN_RTDN_NOTIFICATION_TYPES.has(subNotif.notificationType)
  ) {
    return { handled: false, reason: "unknown_notification_type" };
  }

  const subId = (subNotif.subscriptionId || "").trim();
  if (subId && !ALL_RECOGNIZED_PRODUCT_IDS.has(subId)) {
    return { handled: false, reason: "unrelated_product" };
  }

  const payloadPkg = (payload.packageName || "").trim();
  if (payloadPkg && payloadPkg !== defaultPackageName) {
    return { handled: false, reason: "package_mismatch" };
  }

  const packageName = defaultPackageName.trim();
  const purchaseToken = subNotif.purchaseToken.trim();
  const tokenHash = hashPurchaseToken(purchaseToken);

  // Fetch authoritative state from Google Play Developer API v3
  const playSub = await deps.playApi.getSubscriptionV2(packageName, purchaseToken);
  const lineItem = extractSchoolSubscriptionLineItem(playSub, subId);
  if (!lineItem || !lineItem.productId) {
    return { handled: false, reason: "product_line_item_missing" };
  }
  const actualProductId = lineItem.productId.trim();

  // Locate owning organisation: prefer existing purchase lock, then linkedPurchaseToken lock, then obfuscatedExternalAccountId
  const existingLock = await deps.store.getPurchaseLock(tokenHash);
  const linkedTokenHash = playSub.linkedPurchaseToken
    ? hashPurchaseToken(playSub.linkedPurchaseToken)
    : null;
  const linkedLock = linkedTokenHash ? await deps.store.getPurchaseLock(linkedTokenHash) : null;
  const obfuscatedOrgId = (playSub.externalAccountIdentifiers?.obfuscatedExternalAccountId || "").trim();

  const orgId = existingLock?.orgId || linkedLock?.orgId || obfuscatedOrgId;
  if (!orgId) {
    return { handled: false, reason: "unlinked_organisation" };
  }

  // Never allow an RTDN with a mismatched obfuscatedExternalAccountId to overwrite another org
  if (existingLock && obfuscatedOrgId && existingLock.orgId !== obfuscatedOrgId) {
    return { handled: false, reason: "org_mismatch" };
  }
  if (linkedLock && obfuscatedOrgId && linkedLock.orgId !== obfuscatedOrgId) {
    return { handled: false, reason: "org_mismatch" };
  }

  const rawPlayState = (playSub.subscriptionState || "").trim().toUpperCase();
  if (rawPlayState === "SUBSCRIPTION_STATE_PENDING" && subNotif.notificationType !== 20) {
    return { handled: false, reason: "pending_payment", orgId };
  }

  const activeChildCount = await deps.store.countOrgActiveChildren(orgId);
  const mapped = mapPlaySubscriptionV2ToOrgSubscription(
    playSub,
    tokenHash,
    nowMs,
    existingLock?.plan || linkedLock?.plan || "",
    actualProductId
  );

  // Explicit override if RTDN type is REVOKED (12) — refund/revocation removes ad-free benefit immediately
  if (subNotif.notificationType === 12) {
    mapped.status = "revoked";
    mapped.autoRenewing = false;
  } else if (subNotif.notificationType === 20) {
    mapped.status = "expired";
    mapped.autoRenewing = false;
  }

  const orgPlan = mapToOrgPlanCurrentRecord({
    playSub,
    mappedSub: mapped,
    productId: actualProductId,
    activeChildCount,
    verifiedAtMs: nowMs,
  });

  if (existingLock) {
    // Never let a late RTDN for a replaced/upgraded purchase token overwrite the org's newer active plan.
    if (existingLock.status === "replaced") {
      return { handled: false, reason: "token_replaced", orgId };
    }
    await deps.store.updateOrgSubscriptionOnly(orgId, mapped, orgPlan, linkedTokenHash);
  } else {
    const saveRes = await deps.store.savePurchaseLockAndOrgSubscription({
      tokenHash,
      linkedTokenHash,
      orgId,
      ownerUid: linkedLock?.ownerUid || "play_rtdn",
      productId: actualProductId,
      subscription: mapped,
      orgPlan,
    });
    if (saveRes.conflictOrgId && saveRes.conflictOrgId !== orgId) {
      return { handled: false, reason: "lock_conflict" };
    }
  }

  let acknowledged = false;
  if (shouldAcknowledgePlaySubscription(playSub, mapped.status)) {
    await deps.playApi.acknowledgeSubscription(packageName, actualProductId, purchaseToken);
    acknowledged = true;
  }

  return {
    handled: true,
    reason: "updated",
    orgId,
    subscription: mapped,
    orgPlan,
    acknowledged,
  };
}
