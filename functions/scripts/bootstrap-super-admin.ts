/**
 * ONE-TIME BACKEND-ONLY SUPER ADMIN BOOTSTRAP SCRIPT
 * --------------------------------------------------------------------------
 * Usage (with Application Default Credentials or GOOGLE_APPLICATION_CREDENTIALS):
 *   cd functions
 *   npm install
 *   npm run bootstrap:super-admin -- --email=ag.developer.co@gmail.com
 *
 * Options:
 *   --email=<addr>   Verified email address of the registered Firebase user (defaults to BOOTSTRAP_ADMIN_EMAIL or ag.developer.co@gmail.com)
 *   --dry-run        Validate everything without modifying claims or Firestore
 *   --force          Allow running again even after the one-time lock doc exists
 *
 * Security guarantees:
 *   - Uses Firebase Admin SDK strictly from a trusted terminal/CI environment.
 *   - Never embeds service account credentials or runs from client code.
 *   - Verifies that the target user exists, is not disabled, and has emailVerified === true.
 *   - Refuses re-execution once `platformConfig/superAdminBootstrap` is locked (unless --force).
 */

import { FieldValue } from "firebase-admin/firestore";
import {
  BOOTSTRAP_LOCK_DOC_ID,
  COLLECTIONS,
  FIRESTORE_DATABASE_ID,
  getAdminAuth,
  getAdminDb,
} from "../src/config";
import {
  STATUS_ACTIVE,
  SUPER_ADMIN_ROLE,
  isValidEmail,
  normalizeEmail,
  withSuperAdminClaim,
} from "../src/validators";

const DEFAULT_BOOTSTRAP_SUPER_ADMIN_EMAIL = "ag.developer.co@gmail.com";

function parseArgs(argv: string[]): { email: string; dryRun: boolean; force: boolean } {
  let email = process.env.BOOTSTRAP_ADMIN_EMAIL || DEFAULT_BOOTSTRAP_SUPER_ADMIN_EMAIL;
  let dryRun = false;
  let force = false;

  for (const arg of argv) {
    if (arg.startsWith("--email=")) {
      email = arg.slice("--email=".length);
    } else if (arg === "--dry-run") {
      dryRun = true;
    } else if (arg === "--force") {
      force = true;
    }
  }
  return { email: normalizeEmail(email), dryRun, force };
}

async function main(): Promise<void> {
  const { email, dryRun, force } = parseArgs(process.argv.slice(2));

  if (!isValidEmail(email)) {
    console.error("ERROR: Provide a valid registered email using --email=you@domain.com");
    process.exit(1);
  }

  const auth = getAdminAuth();
  const db = getAdminDb();

  console.log(`Target Firestore database: ${FIRESTORE_DATABASE_ID}`);
  console.log(`Looking up Firebase Authentication account for: ${email}`);

  const lockRef = db.collection(COLLECTIONS.platformConfig).doc(BOOTSTRAP_LOCK_DOC_ID);
  const lockSnap = await lockRef.get();
  if (lockSnap.exists && !force) {
    const existing = lockSnap.data() ?? {};
    console.error(
      `ABORTED: One-time Super Admin bootstrap already completed for ${existing.email || existing.uid} ` +
        `(locked at ${BOOTSTRAP_LOCK_DOC_ID}). Use the Super Admin Management dashboard to add more admins, ` +
        `or pass --force only for emergency disaster recovery.`
    );
    process.exit(1);
  }

  const user = await auth.getUserByEmail(email);
  if (user.disabled) {
    console.error(`ERROR: Account ${email} (uid=${user.uid}) is disabled.`);
    process.exit(1);
  }
  if (!user.emailVerified) {
    console.error(
      `ERROR: Account ${email} (uid=${user.uid}) does NOT have a verified email address. ` +
        `Verify the email first before running bootstrap.`
    );
    process.exit(1);
  }

  const nextClaims = withSuperAdminClaim(user.customClaims);

  if (dryRun) {
    console.log("DRY RUN OK — no changes were written.");
    console.log(JSON.stringify({ uid: user.uid, email, emailVerified: user.emailVerified, nextClaims }, null, 2));
    return;
  }

  // 1. Assign Firebase Custom Claim: superAdmin: true
  await auth.setCustomUserClaims(user.uid, nextClaims);

  // 2. Create Firestore platformAdmins/{uid} document
  await db.collection(COLLECTIONS.platformAdmins).doc(user.uid).set(
    {
      uid: user.uid,
      userId: user.uid,
      email,
      displayName: user.displayName || email,
      role: SUPER_ADMIN_ROLE,
      status: STATUS_ACTIVE,
      isBootstrapOwner: true,
      createdAt: FieldValue.serverTimestamp(),
      assignedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
      createdBy: "bootstrap_script",
      assignedBy: "bootstrap_script",
    },
    { merge: true }
  );

  // 3. Write one-time lock document (prevents repeat execution)
  await lockRef.set({
    completed: true,
    uid: user.uid,
    email,
    completedAt: FieldValue.serverTimestamp(),
    completedBy: "bootstrap_script",
  });

  // 4. Write notification + immutable audit log
  await Promise.all([
    db.collection(COLLECTIONS.users).doc(user.uid).collection(COLLECTIONS.notifications).add({
      type: "SUPER_ADMIN_GRANTED",
      title: "Primary Super Admin Activated",
      message: "Your account has been permanently bootstrapped as the primary LabelPro Business Super Admin. Refresh your session to apply access.",
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    }),
    db.collection(COLLECTIONS.auditLogs).add({
      actorUid: "bootstrap_script",
      actorEmail: "bootstrap_script",
      businessId: "",
      action: "SUPER_ADMIN_BOOTSTRAPPED",
      summary: `Bootstrapped primary Super Admin ${email} (uid=${user.uid})`,
      createdAt: FieldValue.serverTimestamp(),
    }),
  ]);

  console.log("SUCCESS: Primary Super Admin bootstrapped.");
  console.log(`  UID:    ${user.uid}`);
  console.log(`  Email:  ${email}`);
  console.log(`  Claim:  superAdmin = true`);
  console.log(`  Doc:    platformAdmins/${user.uid}`);
  console.log("Next step: Sign out and back in (or tap 'Refresh Admin Claims') to load the updated ID token.");
}

main().catch((err) => {
  console.error("Bootstrap failed:", err?.message || err);
  process.exit(1);
});
