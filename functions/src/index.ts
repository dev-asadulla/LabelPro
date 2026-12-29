import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { COLLECTIONS, FUNCTIONS_REGION, getAdminAuth, getAdminDb } from "./config";
import { requireSuperAdmin, writeAdminAuditLog, writeUserNotification } from "./middleware/auth";
import { applyReviewStatsTransition } from "./reviewStats";
import {
  STATUS_ACTIVE,
  STATUS_REVOKED,
  SUPER_ADMIN_ROLE,
  isValidEmail,
  normalizeEmail,
  safeText,
  validateRevocationTarget,
  withSuperAdminClaim,
  withoutSuperAdminClaim,
} from "./validators";

function toEpochMs(value: unknown): number | null {
  if (value instanceof Timestamp) return value.toMillis();
  if (value && typeof value === "object" && "seconds" in value) {
    const sec = Number((value as { seconds?: unknown }).seconds);
    if (Number.isFinite(sec)) return sec * 1000;
  }
  return null;
}

/**
 * Verifies the caller's Firebase ID token, `superAdmin` custom claim, Auth status,
 * and active Firestore `platformAdmins/{uid}` document.
 */
export const verifySuperAdminStatus = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  const admin = await requireSuperAdmin(request);
  return {
    authorized: true,
    uid: admin.uid,
    email: admin.email,
    role: SUPER_ADMIN_ROLE,
    status: STATUS_ACTIVE,
    isBootstrapOwner: admin.adminDocData.isBootstrapOwner === true,
    claimVerified: true,
  };
});

/**
 * Returns live Super Admin roster (enriched with Firebase Auth verification & claim status),
 * invitation history, and recent administrator audit logs.
 */
export const listSuperAdminOverview = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  await requireSuperAdmin(request);
  const db = getAdminDb();
  const auth = getAdminAuth();

  const [adminsSnap, invitesSnap, logsSnap] = await Promise.all([
    db.collection(COLLECTIONS.platformAdmins).get(),
    db.collection(COLLECTIONS.platformAdminInvites).orderBy("createdAt", "desc").limit(100).get(),
    db.collection(COLLECTIONS.auditLogs).orderBy("createdAt", "desc").limit(100).get(),
  ]);

  const admins = await Promise.all(
    adminsSnap.docs.map(async (doc) => {
      const data = doc.data();
      const uid = typeof data.uid === "string" && data.uid ? data.uid : doc.id;
      let claimVerified = false;
      let authDisabled = false;
      let emailVerified = false;
      try {
        const u = await auth.getUser(uid);
        claimVerified = u.customClaims?.superAdmin === true;
        authDisabled = u.disabled;
        emailVerified = u.emailVerified;
      } catch {
        // User deleted from Auth
        authDisabled = true;
      }
      return {
        id: doc.id,
        uid,
        userId: uid,
        email: typeof data.email === "string" ? data.email : "",
        displayName: typeof data.displayName === "string" ? data.displayName : "",
        role: typeof data.role === "string" ? data.role : SUPER_ADMIN_ROLE,
        status: typeof data.status === "string" ? data.status : STATUS_ACTIVE,
        isBootstrapOwner: data.isBootstrapOwner === true,
        createdBy: typeof data.createdBy === "string" ? data.createdBy : (typeof data.assignedBy === "string" ? data.assignedBy : ""),
        createdAtMs: toEpochMs(data.createdAt ?? data.assignedAt),
        revokedBy: typeof data.revokedBy === "string" ? data.revokedBy : "",
        revokedAtMs: toEpochMs(data.revokedAt),
        claimVerified,
        authDisabled,
        emailVerified,
      };
    })
  );

  const invites = invitesSnap.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      email: typeof data.email === "string" ? data.email : "",
      note: typeof data.note === "string" ? data.note : "",
      status: typeof data.status === "string" ? data.status : "PENDING",
      invitedByUid: typeof data.invitedByUid === "string" ? data.invitedByUid : "",
      invitedByEmail: typeof data.invitedByEmail === "string" ? data.invitedByEmail : "",
      accountExists: data.accountExists === true,
      emailVerified: data.emailVerified === true,
      resolvedUid: typeof data.resolvedUid === "string" ? data.resolvedUid : "",
      createdAtMs: toEpochMs(data.createdAt),
      updatedAtMs: toEpochMs(data.updatedAt),
    };
  });

  const adminLogs = logsSnap.docs
    .map((doc) => {
      const data = doc.data();
      return {
        id: doc.id,
        actorUid: typeof data.actorUid === "string" ? data.actorUid : "",
        actorEmail: typeof data.actorEmail === "string" ? data.actorEmail : "",
        action: typeof data.action === "string" ? data.action : "",
        summary: typeof data.summary === "string" ? data.summary : "",
        createdAtMs: toEpochMs(data.createdAt),
      };
    })
    .filter((l) => l.action.startsWith("ADMIN_") || l.action.startsWith("SUPER_ADMIN_"));

  return { admins, invites, adminLogs };
});

/**
 * Creates an invitation entry in `platformAdminInvites` and checks Firebase Auth
 * to report whether the email already belongs to a registered & verified user.
 */
export const inviteSuperAdmin = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  const actor = await requireSuperAdmin(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const email = normalizeEmail(payload.email);
  const note = safeText(payload.note, 200);

  if (!isValidEmail(email)) {
    throw new HttpsError("invalid-argument", "Enter a valid email address.");
  }

  const auth = getAdminAuth();
  const db = getAdminDb();

  let accountExists = false;
  let emailVerified = false;
  let resolvedUid = "";
  try {
    const user = await auth.getUserByEmail(email);
    accountExists = !user.disabled;
    emailVerified = user.emailVerified;
    resolvedUid = user.uid;
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (code !== "auth/user-not-found") {
      throw new HttpsError("internal", "Could not look up Firebase Authentication account.");
    }
  }

  const inviteRef = db.collection(COLLECTIONS.platformAdminInvites).doc();
  await inviteRef.set({
    email,
    note,
    status: "PENDING",
    accountExists,
    emailVerified,
    resolvedUid,
    invitedByUid: actor.uid,
    invitedByEmail: actor.email,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  await writeAdminAuditLog({
    actorUid: actor.uid,
    actorEmail: actor.email,
    action: "ADMIN_INVITED",
    summary: `Invited ${email} (accountExists=${accountExists}, emailVerified=${emailVerified})`,
  });

  return {
    inviteId: inviteRef.id,
    email,
    accountExists,
    emailVerified,
    resolvedUid,
    status: "PENDING",
  };
});

/**
 * Grants `superAdmin: true` custom claim + active `platformAdmins/{uid}` record
 * strictly via Firebase Admin SDK after verifying Auth account existence,
 * email verification, active status, and explicit confirmation flag.
 */
export const grantSuperAdminAccess = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  const actor = await requireSuperAdmin(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const email = normalizeEmail(payload.email);
  const confirmed = payload.confirmed === true;

  if (!isValidEmail(email)) {
    throw new HttpsError("invalid-argument", "Enter a valid email address.");
  }
  if (!confirmed) {
    throw new HttpsError("failed-precondition", "Explicit confirmation is required to grant Super Admin access.");
  }

  const auth = getAdminAuth();
  const db = getAdminDb();

  let targetUser;
  try {
    targetUser = await auth.getUserByEmail(email);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (code === "auth/user-not-found") {
      throw new HttpsError("not-found", `No registered Firebase account found for ${email}. Ask them to sign in first.`);
    }
    throw new HttpsError("internal", "Could not verify target Firebase account.");
  }

  if (targetUser.disabled) {
    throw new HttpsError("failed-precondition", "Target Firebase account is disabled.");
  }
  if (!targetUser.emailVerified) {
    throw new HttpsError("failed-precondition", "Target email must be verified before granting Super Admin access.");
  }

  const adminRef = db.collection(COLLECTIONS.platformAdmins).doc(targetUser.uid);
  const existingSnap = await adminRef.get();
  const existingData = existingSnap.data();

  // Assign custom claim while preserving any existing claims
  const nextClaims = withSuperAdminClaim(targetUser.customClaims);
  await auth.setCustomUserClaims(targetUser.uid, nextClaims);

  await adminRef.set(
    {
      uid: targetUser.uid,
      userId: targetUser.uid,
      email,
      displayName: targetUser.displayName || email,
      role: SUPER_ADMIN_ROLE,
      status: STATUS_ACTIVE,
      isBootstrapOwner: existingData?.isBootstrapOwner === true,
      createdBy: existingData?.createdBy || actor.email || actor.uid,
      assignedBy: actor.email || actor.uid,
      createdAt: existingData?.createdAt || FieldValue.serverTimestamp(),
      assignedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
      revokedAt: null,
      revokedBy: "",
    },
    { merge: true }
  );

  // Mark matching pending invitations as ACCEPTED
  const invitesSnap = await db
    .collection(COLLECTIONS.platformAdminInvites)
    .where("email", "==", email)
    .get();
  const batch = db.batch();
  invitesSnap.docs.forEach((doc) => {
    if (doc.data().status === "PENDING") {
      batch.update(doc.ref, {
        status: "ACCEPTED",
        accountExists: true,
        emailVerified: true,
        resolvedUid: targetUser.uid,
        resolvedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  });
  await batch.commit();

  await Promise.all([
    writeUserNotification({
      uid: targetUser.uid,
      type: "SUPER_ADMIN_GRANTED",
      title: "Super Admin Access Granted",
      message: `Your account was granted Super Admin privileges by ${actor.email}. Refresh your session or sign in again to activate access.`,
    }),
    writeAdminAuditLog({
      actorUid: actor.uid,
      actorEmail: actor.email,
      action: "ADMIN_GRANTED",
      summary: `Granted Super Admin access to ${email} (uid=${targetUser.uid})`,
    }),
  ]);

  return {
    uid: targetUser.uid,
    email,
    role: SUPER_ADMIN_ROLE,
    status: STATUS_ACTIVE,
    claimAssigned: true,
  };
});

/**
 * Revokes `superAdmin` custom claim, updates Firestore status to `revoked`,
 * revokes all active refresh tokens immediately, and logs the revocation.
 */
export const revokeSuperAdminAccess = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  const actor = await requireSuperAdmin(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const targetUid = safeText(payload.uid, 128);
  const confirmed = payload.confirmed === true;

  if (!confirmed) {
    throw new HttpsError("failed-precondition", "Explicit confirmation is required to revoke Super Admin access.");
  }

  const db = getAdminDb();
  const auth = getAdminAuth();

  const adminRef = db.collection(COLLECTIONS.platformAdmins).doc(targetUid);
  const adminSnap = await adminRef.get();
  if (!adminSnap.exists) {
    throw new HttpsError("not-found", "Administrator record not found.");
  }
  const targetRecord = adminSnap.data() ?? {};

  const guard = validateRevocationTarget({
    actorUid: actor.uid,
    targetUid,
    targetRecord,
  });
  if (!guard.allowed) {
    throw new HttpsError("failed-precondition", guard.message || "Revocation blocked.");
  }

  const targetEmail = typeof targetRecord.email === "string" ? targetRecord.email : targetUid;

  // Remove custom claim + revoke refresh tokens immediately
  try {
    const targetUser = await auth.getUser(targetUid);
    const strippedClaims = withoutSuperAdminClaim(targetUser.customClaims);
    await auth.setCustomUserClaims(targetUid, strippedClaims);
    await auth.revokeRefreshTokens(targetUid);
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code;
    if (code !== "auth/user-not-found") {
      throw new HttpsError("internal", "Could not revoke Firebase Auth claims or refresh tokens.");
    }
  }

  await adminRef.update({
    status: STATUS_REVOKED,
    revokedBy: actor.email || actor.uid,
    revokedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  // Mark matching invites revoked
  if (targetEmail.includes("@")) {
    const invitesSnap = await db
      .collection(COLLECTIONS.platformAdminInvites)
      .where("email", "==", normalizeEmail(targetEmail))
      .get();
    const batch = db.batch();
    invitesSnap.docs.forEach((doc) => {
      batch.update(doc.ref, {
        status: "REVOKED",
        updatedAt: FieldValue.serverTimestamp(),
      });
    });
    await batch.commit();
  }

  await Promise.all([
    writeUserNotification({
      uid: targetUid,
      type: "SUPER_ADMIN_REVOKED",
      title: "Super Admin Access Revoked",
      message: `Your Super Admin privileges were revoked by ${actor.email}. Active sessions have been invalidated.`,
    }),
    writeAdminAuditLog({
      actorUid: actor.uid,
      actorEmail: actor.email,
      action: "ADMIN_REVOKED",
      summary: `Revoked Super Admin access and invalidated tokens for ${targetEmail} (uid=${targetUid})`,
    }),
  ]);

  return {
    uid: targetUid,
    email: targetEmail,
    status: STATUS_REVOKED,
    tokensRevoked: true,
  };
});

/**
 * Cancels a pending Super Admin invitation.
 */
export const cancelSuperAdminInvite = onCall({ region: FUNCTIONS_REGION }, async (request) => {
  const actor = await requireSuperAdmin(request);
  const payload = (request.data ?? {}) as Record<string, unknown>;
  const inviteId = safeText(payload.inviteId, 128);
  if (!inviteId) {
    throw new HttpsError("invalid-argument", "Invitation ID is required.");
  }

  const db = getAdminDb();
  const ref = db.collection(COLLECTIONS.platformAdminInvites).doc(inviteId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Invitation not found.");
  }
  const email = typeof snap.data()?.email === "string" ? snap.data()?.email : "";

  await ref.update({
    status: "REVOKED",
    updatedAt: FieldValue.serverTimestamp(),
  });

  await writeAdminAuditLog({
    actorUid: actor.uid,
    actorEmail: actor.email,
    action: "ADMIN_INVITE_REVOKED",
    summary: `Cancelled Super Admin invitation for ${email}`,
  });

  return { inviteId, status: "REVOKED" };
});

/**
 * Maintains `appReviewStats/summary` atomically whenever a review is created,
 * edited, moderated (APPROVED / HIDDEN / PENDING), or deleted.
 * Ordinary clients and Super Admin clients cannot write `appReviewStats/summary`.
 *
 * NOTE: Requires Firebase Blaze plan to deploy Cloud Functions.
 * On Spark Free, the Android Super Admin dashboard automatically falls back
 * to server-side Firestore count()/average() aggregation queries.
 */
export const syncAppReviewStats = onDocumentWritten(
  {
    document: `${COLLECTIONS.appReviews}/{userId}`,
    region: FUNCTIONS_REGION,
  },
  async (event) => {
    const db = getAdminDb();
    const statsRef = db.collection(COLLECTIONS.appReviewStats).doc("summary");
    const beforeDoc = event.data?.before.exists ? event.data.before.data() : null;
    const afterDoc = event.data?.after.exists ? event.data.after.data() : null;

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(statsRef);
      const current = snap.exists ? snap.data() : null;
      const next = applyReviewStatsTransition(
        current as Parameters<typeof applyReviewStatsTransition>[0],
        beforeDoc,
        afterDoc
      );
      tx.set(statsRef, {
        ...next,
        updatedAt: FieldValue.serverTimestamp(),
      });
    });
  }
);
