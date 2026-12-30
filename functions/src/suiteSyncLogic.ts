import { DomainFunctionError } from "./subscriptionLogic";

export const ALLOWED_UI_PATTERNS = new Set([
  "AURORA_GLASS",
  "CLEAN_PAPER",
  "ROYAL_CAMPUS",
  "CARTOON_POP",
  "EMERALD_SCHOLAR",
  "SUNSET_TERRACOTTA",
  "MIDNIGHT_CYBER",
  "PASTEL_CLOUD",
  "CLASSIC_SLATE",
  "WARM_PARCHMENT",
]);

const SAFE_DOC_ID_RE = /^[A-Za-z0-9_-]{1,128}$/;

export interface SuiteSyncDataStore {
  hasLinkedGuardianChild(orgId: string, uid: string): Promise<boolean>;
  hasLinkedGuardianStudent(orgId: string, uid: string, studentId: string): Promise<boolean>;
  isActiveOrgMember(orgId: string, uid: string): Promise<boolean>;
  isActiveOrgOwner(orgId: string, uid: string): Promise<boolean>;
  upsertGuardianLink(orgId: string, uid: string): Promise<void>;
  saveGatewayIntent(params: {
    orgId: string;
    referenceId: string;
    studentId: string;
    amountPaise: number;
    payerUid: string;
    upiUri: string;
    recordedAtMs: number;
  }): Promise<void>;
}

export async function registerParentSuiteAccessCore(
  store: SuiteSyncDataStore,
  params: { callerUid: string; orgId: string }
): Promise<{ granted: boolean; role: "member" | "guardian" }> {
  const uid = (params.callerUid || "").trim();
  const orgId = (params.orgId || "").trim();
  if (!uid) {
    throw new DomainFunctionError("unauthenticated", "Sign in required.");
  }
  if (!orgId || !SAFE_DOC_ID_RE.test(orgId)) {
    throw new DomainFunctionError("invalid-argument", "Invalid organisation ID.");
  }

  const isMember = await store.isActiveOrgMember(orgId, uid);
  if (isMember) {
    await store.upsertGuardianLink(orgId, uid);
    return { granted: true, role: "member" };
  }

  const hasChild = await store.hasLinkedGuardianChild(orgId, uid);
  if (!hasChild) {
    throw new DomainFunctionError(
      "permission-denied",
      "No active child link found for this guardian in this organisation."
    );
  }
  await store.upsertGuardianLink(orgId, uid);
  return { granted: true, role: "guardian" };
}

export async function verifyOnlineFeeGatewayIntentCore(
  store: SuiteSyncDataStore,
  params: {
    callerUid: string;
    orgId: string;
    studentId: string;
    referenceId: string;
    amountPaise: number;
    upiUri: string;
    nowMs?: number;
  }
): Promise<{ referenceId: string; status: "RECORDED"; recordedAtMs: number }> {
  const uid = (params.callerUid || "").trim();
  const orgId = (params.orgId || "").trim();
  const studentId = (params.studentId || "").trim();
  const referenceId = (params.referenceId || "").trim();
  const amountPaise = Math.trunc(Number(params.amountPaise || 0));
  const upiUri = (params.upiUri || "").trim();
  const recordedAtMs = params.nowMs ?? Date.now();

  if (!uid) {
    throw new DomainFunctionError("unauthenticated", "Sign in required.");
  }
  if (!orgId || !studentId || !referenceId) {
    throw new DomainFunctionError(
      "invalid-argument",
      "orgId, studentId, and referenceId are required."
    );
  }
  if (!SAFE_DOC_ID_RE.test(orgId) || !SAFE_DOC_ID_RE.test(studentId)) {
    throw new DomainFunctionError(
      "invalid-argument",
      "Invalid organisation or student ID format."
    );
  }
  if (!/^[A-Za-z0-9_-]{3,80}$/.test(referenceId)) {
    throw new DomainFunctionError(
      "invalid-argument",
      "Invalid payment reference format."
    );
  }
  if (!Number.isFinite(amountPaise) || amountPaise <= 0 || amountPaise > 100_000_000) {
    throw new DomainFunctionError("invalid-argument", "Invalid fee payment amount.");
  }
  if (!upiUri.startsWith("upi://pay?")) {
    throw new DomainFunctionError("invalid-argument", "UPI checkout URI must start with upi://pay?.");
  }

  const isMember = await store.isActiveOrgMember(orgId, uid);
  if (!isMember) {
    const linkedToStudent = await store.hasLinkedGuardianStudent(orgId, uid, studentId);
    if (!linkedToStudent) {
      throw new DomainFunctionError(
        "permission-denied",
        "Caller is not authorized for this student."
      );
    }
  }

  await store.saveGatewayIntent({
    orgId,
    referenceId,
    studentId,
    amountPaise,
    payerUid: uid,
    upiUri: upiUri.slice(0, 320),
    recordedAtMs,
  });

  return { referenceId, status: "RECORDED", recordedAtMs };
}
