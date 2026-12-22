import { getApps, initializeApp, App } from "firebase-admin/app";
import { getAuth, Auth } from "firebase-admin/auth";
import { getFirestore, Firestore } from "firebase-admin/firestore";

/**
 * Named Firestore Enterprise database provisioned for LabelPro Business.
 * Always target this explicit database ID (never the unprovisioned "(default)").
 */
export const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-labelpro-f47e6646-0df8-4bf4-ad64-4b35c9018c70";

export const FUNCTIONS_REGION = process.env.FUNCTIONS_REGION || "asia-southeast1";

export const COLLECTIONS = {
  platformAdmins: "platformAdmins",
  platformAdminInvites: "platformAdminInvites",
  platformConfig: "platformConfig",
  auditLogs: "auditLogs",
  users: "users",
  notifications: "notifications",
} as const;

export const BOOTSTRAP_LOCK_DOC_ID = "superAdminBootstrap";

let cachedApp: App | null = null;

export function getAdminApp(): App {
  if (cachedApp) return cachedApp;
  const existing = getApps();
  if (existing.length > 0) {
    cachedApp = existing[0];
    return cachedApp;
  }
  // Uses Application Default Credentials (GOOGLE_APPLICATION_CREDENTIALS or Cloud Functions runtime identity).
  // Never embed or hardcode service account private keys in source code.
  cachedApp = initializeApp();
  return cachedApp;
}

export function getAdminAuth(): Auth {
  return getAuth(getAdminApp());
}

export function getAdminDb(): Firestore {
  return getFirestore(getAdminApp(), FIRESTORE_DATABASE_ID);
}
