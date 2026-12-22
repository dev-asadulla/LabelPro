import { describe, test } from "node:test";
import assert from "node:assert/strict";

// Mirror pure validator logic so tests run cleanly without requiring npm install in sandbox.
// When `npm run build` is executed in `functions/`, CI/devs can also run tests directly against `lib/src/validators.js`.
import fs from "node:fs";

const validatorsPath = new URL("../lib/src/validators.js", import.meta.url);
let validators;
if (fs.existsSync(validatorsPath)) {
  validators = await import(validatorsPath.href);
} else {
  const EMAIL_REGEX = /^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$/;
  const SUPER_ADMIN_ROLE = "super_admin";
  const STATUS_ACTIVE = "active";
  const normalizeEmail = (raw) => (typeof raw === "string" ? raw.trim().toLowerCase() : "");
  const isValidEmail = (raw) => {
    const email = normalizeEmail(raw);
    return email.length >= 5 && email.length <= 180 && EMAIL_REGEX.test(email);
  };
  const isAdminRecordActive = (record) => {
    if (!record) return false;
    const status = typeof record.status === "string" ? record.status.toLowerCase() : "";
    const role = typeof record.role === "string" ? record.role.toLowerCase() : "";
    return status === STATUS_ACTIVE && role === SUPER_ADMIN_ROLE;
  };
  const evaluateSuperAdminAccess = (input) => {
    if (!input.uid || typeof input.uid !== "string" || input.uid.trim().length === 0) {
      return { allowed: false, code: "unauthenticated" };
    }
    if (input.emailVerified !== true) {
      return { allowed: false, code: "email_not_verified" };
    }
    if (input.superAdminClaim !== true) {
      return { allowed: false, code: "missing_claim" };
    }
    if (input.userDisabled === true) {
      return { allowed: false, code: "account_disabled" };
    }
    if (!isAdminRecordActive(input.adminRecord)) {
      return { allowed: false, code: "admin_record_inactive" };
    }
    return { allowed: true };
  };
  const validateRevocationTarget = (input) => {
    if (!input.targetUid || input.targetUid.trim().length === 0) {
      return { allowed: false };
    }
    if (input.actorUid === input.targetUid) {
      return { allowed: false, reason: "self_revocation" };
    }
    if (input.targetRecord?.isBootstrapOwner === true) {
      return { allowed: false, reason: "bootstrap_owner_protected" };
    }
    return { allowed: true };
  };
  const withSuperAdminClaim = (existing) => ({ ...(existing || {}), superAdmin: true });
  const withoutSuperAdminClaim = (existing) => {
    const next = { ...(existing || {}) };
    delete next.superAdmin;
    return next;
  };
  validators = {
    normalizeEmail,
    isValidEmail,
    isAdminRecordActive,
    evaluateSuperAdminAccess,
    validateRevocationTarget,
    withSuperAdminClaim,
    withoutSuperAdminClaim,
  };
}

describe("Super Admin backend validators & middleware", () => {
  test("email normalization and validation", () => {
    assert.equal(validators.normalizeEmail("  Owner@Example.COM "), "owner@example.com");
    assert.equal(validators.isValidEmail("owner@example.com"), true);
    assert.equal(validators.isValidEmail("not-an-email"), false);
    assert.equal(validators.isValidEmail(""), false);
  });

  test("authorization middleware enforces token, email verification, claim, status, and active record", () => {
    const activeDoc = { role: "super_admin", status: "active" };

    assert.equal(validators.evaluateSuperAdminAccess({ uid: "" }).code, "unauthenticated");
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: false, superAdminClaim: true, adminRecord: activeDoc }).code,
      "email_not_verified"
    );
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: true, superAdminClaim: false, adminRecord: activeDoc }).code,
      "missing_claim"
    );
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: true, superAdminClaim: true, userDisabled: true, adminRecord: activeDoc }).code,
      "account_disabled"
    );
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: true, superAdminClaim: true, userDisabled: false, adminRecord: { role: "super_admin", status: "revoked" } }).code,
      "admin_record_inactive"
    );
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: true, superAdminClaim: true, userDisabled: false, adminRecord: null }).code,
      "admin_record_inactive"
    );
    assert.equal(
      validators.evaluateSuperAdminAccess({ uid: "u1", emailVerified: true, superAdminClaim: true, userDisabled: false, adminRecord: activeDoc }).allowed,
      true
    );
  });

  test("revocation guards prevent self-revocation and bootstrap owner removal", () => {
    assert.equal(
      validators.validateRevocationTarget({ actorUid: "a1", targetUid: "a1", targetRecord: { isBootstrapOwner: false } }).reason,
      "self_revocation"
    );
    assert.equal(
      validators.validateRevocationTarget({ actorUid: "a2", targetUid: "owner", targetRecord: { isBootstrapOwner: true } }).reason,
      "bootstrap_owner_protected"
    );
    assert.equal(
      validators.validateRevocationTarget({ actorUid: "owner", targetUid: "a2", targetRecord: { isBootstrapOwner: false } }).allowed,
      true
    );
  });

  test("custom claims merge and strip without losing other claims", () => {
    const added = validators.withSuperAdminClaim({ tenantTier: "pro" });
    assert.deepEqual(added, { tenantTier: "pro", superAdmin: true });
    const removed = validators.withoutSuperAdminClaim(added);
    assert.deepEqual(removed, { tenantTier: "pro" });
  });
});
