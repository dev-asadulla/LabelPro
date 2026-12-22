import { FieldValue } from "firebase-admin/firestore";
import { UserRecord } from "firebase-admin/auth";
import { CallableRequest, HttpsError } from "firebase-functions/v2/https";
import { COLLECTIONS, getAdminAuth, getAdminDb } from "../config";
import { evaluateSuperAdminAccess, safeText } from "../validators";

export interface VerifiedSuperAdminContext {
  uid: string;
  email: string;
  displayName: string;
  userRecord: UserRecord;
  adminDocData: Record<string, unknown>;
}

/**
 * Reusable backend authorization middleware for ALL privileged Cloud Functions.
 * Strictly verifies:
 *  1. Valid Firebase Auth ID token
 *  2. Verified email address
 *  3. Custom claim `superAdmin === true`
 *  4. Live Firebase Auth account status (`!disabled`)
 *  5. Matching active `platformAdmins/{uid}` record (`role: super_admin`, `status: active`)
 */
export async function requireSuperAdmin(
  request: CallableRequest<unknown>
): Promise<VerifiedSuperAdminContext> {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }

  const uid = request.auth.uid;
  const token = request.auth.token;
  const auth = getAdminAuth();
  const db = getAdminDb();

  let userRecord: UserRecord;
  try {
    userRecord = await auth.getUser(uid);
  } catch {
    throw new HttpsError("unauthenticated", "Authenticated account could not be verified.");
  }

  const adminSnap = await db.collection(COLLECTIONS.platformAdmins).doc(uid).get();
  const adminDocData = adminSnap.exists ? (adminSnap.data() ?? null) : null;

  const check = evaluateSuperAdminAccess({
    uid,
    emailVerified: token.email_verified === true && userRecord.emailVerified === true,
    superAdminClaim: token.superAdmin === true && userRecord.customClaims?.superAdmin === true,
    userDisabled: userRecord.disabled,
    adminRecord: adminDocData,
  });

  if (!check.allowed) {
    const httpCode = check.code === "unauthenticated" ? "unauthenticated" : "permission-denied";
    throw new HttpsError(httpCode, check.message || "Super Admin authorization denied.");
  }

  return {
    uid,
    email: (userRecord.email || "").toLowerCase(),
    displayName: userRecord.displayName || userRecord.email || uid,
    userRecord,
    adminDocData: adminDocData as Record<string, unknown>,
  };
}

export async function writeAdminAuditLog(params: {
  actorUid: string;
  actorEmail: string;
  action: string;
  summary: string;
  businessId?: string;
}): Promise<void> {
  const db = getAdminDb();
  await db.collection(COLLECTIONS.auditLogs).add({
    actorUid: safeText(params.actorUid, 128),
    actorEmail: safeText(params.actorEmail, 180),
    businessId: safeText(params.businessId || "", 128),
    action: safeText(params.action, 80),
    summary: safeText(params.summary, 300),
    createdAt: FieldValue.serverTimestamp(),
  });
}

export async function writeUserNotification(params: {
  uid: string;
  type: string;
  title: string;
  message: string;
}): Promise<void> {
  const db = getAdminDb();
  await db
    .collection(COLLECTIONS.users)
    .doc(params.uid)
    .collection(COLLECTIONS.notifications)
    .add({
      type: safeText(params.type, 64),
      title: safeText(params.title, 120),
      message: safeText(params.message, 400),
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
}
