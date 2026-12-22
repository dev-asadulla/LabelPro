/**
 * Pure validation & policy helpers shared by Cloud Functions, the CLI bootstrap script,
 * and Node unit tests (zero firebase-admin runtime dependency).
 */

export const SUPER_ADMIN_ROLE = "super_admin";
export const STATUS_ACTIVE = "active";
export const STATUS_REVOKED = "revoked";

const EMAIL_REGEX = /^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$/;

export function normalizeEmail(raw: unknown): string {
  if (typeof raw !== "string") return "";
  return raw.trim().toLowerCase();
}

export function isValidEmail(raw: unknown): boolean {
  const email = normalizeEmail(raw);
  return email.length >= 5 && email.length <= 180 && EMAIL_REGEX.test(email);
}

export function safeText(raw: unknown, maxLen: number): string {
  if (typeof raw !== "string") return "";
  return raw.trim().slice(0, maxLen);
}

export function isAdminRecordActive(record: Record<string, unknown> | undefined | null): boolean {
  if (!record) return false;
  const status = typeof record.status === "string" ? record.status.toLowerCase() : "";
  const role = typeof record.role === "string" ? record.role.toLowerCase() : "";
  return status === STATUS_ACTIVE && role === SUPER_ADMIN_ROLE;
}

export interface AuthTokenCheckInput {
  uid?: string | null;
  emailVerified?: boolean | null;
  superAdminClaim?: unknown;
  userDisabled?: boolean | null;
  adminRecord?: Record<string, unknown> | null;
}

export type AuthCheckFailureCode =
  | "unauthenticated"
  | "email_not_verified"
  | "missing_claim"
  | "account_disabled"
  | "admin_record_inactive";

export interface AuthCheckResult {
  allowed: boolean;
  code?: AuthCheckFailureCode;
  message?: string;
}

/**
 * Verifies all 4 required pillars of Super Admin authorization:
 *  1. Valid Firebase Auth identity (UID)
 *  2. Verified email address
 *  3. Custom claim `superAdmin === true`
 *  4. Matching active `platformAdmins/{uid}` record with `role: super_admin` and non-disabled Auth account
 */
export function evaluateSuperAdminAccess(input: AuthTokenCheckInput): AuthCheckResult {
  if (!input.uid || typeof input.uid !== "string" || input.uid.trim().length === 0) {
    return {
      allowed: false,
      code: "unauthenticated",
      message: "Authentication required.",
    };
  }
  if (input.emailVerified !== true) {
    return {
      allowed: false,
      code: "email_not_verified",
      message: "Verified email address is required for Super Admin access.",
    };
  }
  if (input.superAdminClaim !== true) {
    return {
      allowed: false,
      code: "missing_claim",
      message: "Missing required superAdmin custom claim.",
    };
  }
  if (input.userDisabled === true) {
    return {
      allowed: false,
      code: "account_disabled",
      message: "This administrator account has been disabled.",
    };
  }
  if (!isAdminRecordActive(input.adminRecord)) {
    return {
      allowed: false,
      code: "admin_record_inactive",
      message: "No active Super Admin record found for this account.",
    };
  }
  return { allowed: true };
}

export interface RevocationGuardInput {
  actorUid: string;
  targetUid: string;
  targetRecord: Record<string, unknown> | null | undefined;
}

export function validateRevocationTarget(input: RevocationGuardInput): AuthCheckResult & { reason?: string } {
  if (!input.targetUid || input.targetUid.trim().length === 0) {
    return { allowed: false, message: "Target user UID is required." };
  }
  if (input.actorUid === input.targetUid) {
    return {
      allowed: false,
      reason: "self_revocation",
      message: "Administrators cannot revoke their own Super Admin access.",
    };
  }
  if (input.targetRecord?.isBootstrapOwner === true) {
    return {
      allowed: false,
      reason: "bootstrap_owner_protected",
      message: "The primary bootstrap Super Admin owner cannot be revoked from the dashboard.",
    };
  }
  return { allowed: true };
}

export function withSuperAdminClaim(
  existingClaims: Record<string, unknown> | undefined | null
): Record<string, unknown> {
  return { ...(existingClaims || {}), superAdmin: true };
}

export function withoutSuperAdminClaim(
  existingClaims: Record<string, unknown> | undefined | null
): Record<string, unknown> {
  const next: Record<string, unknown> = { ...(existingClaims || {}) };
  delete next.superAdmin;
  return next;
}
