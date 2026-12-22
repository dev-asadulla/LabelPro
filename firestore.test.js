const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";
const ADMIN_EMAIL = "hstujunior@gmail.com";
const ADMIN_UID = "super_admin_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validBusinessPayload(ownerId, overrides = {}) {
  const ts = pastDate(10000);
  return {
    ownerId,
    name: "Apex Retail Dhaka",
    ownerName: "Alice Rahman",
    email: "alice@apex.example",
    currency: "BDT",
    language: "en",
    status: "ACTIVE",
    planId: "FREE",
    memberUids: [ownerId],
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validProductPayload(bizId, ownerId, overrides = {}) {
  const ts = pastDate(8000);
  return {
    businessId: bizId,
    ownerId,
    memberUids: [ownerId],
    name: "Organic Green Tea",
    sku: "TEA-001",
    barcode: "8941234567890",
    barcodeFormat: "EAN_13",
    purchasePrice: 120,
    sellingPrice: 185,
    discountPercent: 10,
    stock: 40,
    lowStockThreshold: 10,
    unit: "pack",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or create businesses", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("businesses").get());
  await assertFails(
    db.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
});

test("Business owner can create workspace, update allowed fields, and list own workspaces", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").update({
      name: "Apex Retail Ltd",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("businesses").where("memberUids", "array-contains", ALICE_UID).get()
  );
  // Cannot self-upgrade planId or status
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice").update({
      planId: "ENTERPRISE",
      updatedAt: pastDate(500),
    })
  );
  // Unfiltered list must fail
  await assertFails(aliceDb.collection("businesses").get());
});

test("Strict tenant isolation prevents Bob from reading or writing Alice's products", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("products")
      .doc("prod_1")
      .set(validProductPayload("biz_alice", ALICE_UID))
  );

  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").get()
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("products")
      .doc("prod_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("products")
      .doc("prod_1")
      .update({ name: "Hijacked", updatedAt: pastDate(1000) })
  );
});

test("Billing records are immutable and stock transactions are append-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("billingRecords")
      .doc("bill_1")
      .set({
        businessId: "biz_alice",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        productId: "prod_1",
        productName: "Organic Green Tea",
        historicalPrice: 185,
        quantity: 20,
        totalAmount: 3700,
        currency: "BDT",
        templateName: "Classic Retail",
        widthMm: 50,
        heightMm: 30,
        createdBy: ALICE_UID,
        createdAt: pastDate(3000),
      })
  );
  await assertFails(
    aliceDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("billingRecords")
      .doc("bill_1")
      .update({ totalAmount: 0 })
  );
});

async function seedPlatformAdmin(uid, email, overrides = {}) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("platformAdmins").doc(uid).set({
      uid,
      userId: uid,
      email,
      displayName: "Primary Super Admin",
      role: "super_admin",
      status: "active",
      isBootstrapOwner: true,
      createdBy: "bootstrap_script",
      createdAt: pastDate(10000),
      ...overrides,
    });
  });
}

test("Customers cannot self-upgrade subscriptions; claim + active record Super Admin can manage plans and subscriptions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const emailOnlyDb = testEnv
    .authenticatedContext("email_only_uid", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const claimOnlyDb = testEnv
    .authenticatedContext("claim_only_uid", { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  const unverifiedClaimDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false, superAdmin: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();

  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);
  await seedPlatformAdmin("spoof_uid", ADMIN_EMAIL);

  await assertSucceeds(
    aliceDb.collection("subscriptions").doc("biz_alice").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      planId: "FREE",
      status: "TRIAL",
      billingCycle: "MONTHLY",
      updatedAt: pastDate(2000),
    })
  );
  // Customer cannot upgrade self
  await assertFails(
    aliceDb.collection("subscriptions").doc("biz_alice").update({
      planId: "PRO",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
  // Email-only (no custom claim) MUST be denied
  await assertFails(
    emailOnlyDb.collection("subscriptions").doc("biz_alice").update({
      planId: "ENTERPRISE",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
  // Custom claim without active platformAdmins doc MUST be denied
  await assertFails(
    claimOnlyDb.collection("subscriptions").doc("biz_alice").update({
      planId: "ENTERPRISE",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
  // Unverified email with claim MUST be denied
  await assertFails(
    unverifiedClaimDb.collection("subscriptions").doc("biz_alice").update({
      planId: "ENTERPRISE",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
  // Verified email + superAdmin claim + active platformAdmins doc SUCCEEDS
  await assertSucceeds(
    adminDb.collection("subscriptions").doc("biz_alice").update({
      planId: "BUSINESS",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("subscriptionPlans").doc("PRO").set({
      planCode: "PRO",
      name: "Pro",
      monthlyPrice: 990,
      yearlyPrice: 9900,
      currency: "BDT",
      productLimit: 1000,
      staffLimit: 5,
      monthlyPdfLimit: 500,
      barcodeLimit: 5000,
      qrLimit: 5000,
      trialDays: 14,
      visible: true,
      features: ["Bulk PDF", "Custom QR"],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("subscriptionPlans").doc("PRO").update({ monthlyPrice: 0 })
  );
});

test("Rejects extra @DocumentId 'id' field and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("businesses").doc("biz_bad").set({
      ...validBusinessPayload(ALICE_UID),
      id: "biz_bad",
    })
  );
  await assertFails(
    aliceDb.collection("businesses").doc("biz_future").set(
      validBusinessPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
});

test("Admin SDK-only collections block ALL client writes; revoked admins lose access; notifications are owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  const revokedAdminDb = testEnv
    .authenticatedContext("revoked_uid", { email: "revoked@example.com", email_verified: true, superAdmin: true })
    .firestore();

  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);
  await seedPlatformAdmin("revoked_uid", "revoked@example.com", { status: "revoked", isBootstrapOwner: false });

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("platformAdminInvites").doc("inv_1").set({
      email: "co-admin@example.com",
      status: "PENDING",
      invitedByUid: ADMIN_UID,
      invitedByEmail: ADMIN_EMAIL,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    });
    await db.collection("platformConfig").doc("superAdminBootstrap").set({
      completed: true,
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
    });
    await db.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").set({
      type: "SUPER_ADMIN_GRANTED",
      title: "Access Granted",
      message: "Welcome",
      read: false,
      createdAt: pastDate(1000),
    });
  });

  // Regular user cannot create privateOwnerWorkspace
  await assertFails(
    aliceDb.collection("businesses").doc("biz_fake_owner").set(
      validBusinessPayload(ALICE_UID, { privateOwnerWorkspace: true })
    )
  );

  // Regular user AND even Super Admin cannot write directly to platformAdmins/invites/config
  await assertFails(
    aliceDb.collection("platformAdmins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@apex.example",
      role: "super_admin",
      status: "active",
    })
  );
  await assertFails(
    adminDb.collection("platformAdmins").doc("co_admin_uid").set({
      uid: "co_admin_uid",
      email: "co-admin@example.com",
      role: "super_admin",
      status: "active",
    })
  );
  await assertFails(
    adminDb.collection("platformAdminInvites").doc("inv_2").set({
      email: "someone@example.com",
      status: "PENDING",
      invitedByUid: ADMIN_UID,
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(adminDb.collection("platformConfig").doc("superAdminBootstrap").get());

  // Verified active Super Admin can READ invites & admins; revoked admin & regular user CANNOT
  await assertSucceeds(adminDb.collection("platformAdminInvites").doc("inv_1").get());
  await assertSucceeds(adminDb.collection("platformAdmins").get());
  await assertFails(revokedAdminDb.collection("platformAdminInvites").doc("inv_1").get());
  await assertFails(aliceDb.collection("platformAdminInvites").doc("inv_1").get());

  // Users can read own platformAdmins doc (to check status) but not others
  await assertSucceeds(revokedAdminDb.collection("platformAdmins").doc("revoked_uid").get());
  await assertFails(aliceDb.collection("platformAdmins").doc(ADMIN_UID).get());

  // Client cannot forge privileged ADMIN_* / SUPER_ADMIN_* audit logs
  await assertFails(
    aliceDb.collection("auditLogs").doc("fake_admin_log").set({
      actorUid: ALICE_UID,
      actorEmail: "alice@apex.example",
      businessId: "",
      action: "ADMIN_GRANTED",
      summary: "Forged log",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("auditLogs").doc("biz_log").set({
      actorUid: ALICE_UID,
      actorEmail: "alice@apex.example",
      businessId: "biz_alice",
      action: "WORKSPACE_CREATED",
      summary: "Created workspace",
      createdAt: pastDate(1000),
    })
  );

  // Notifications: owner can read and mark read, cannot create/delete or touch another user's
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").update({ read: true }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n2").set({
    type: "SPOOF",
    title: "Spoof",
    message: "Spoof",
    read: false,
    createdAt: pastDate(1000),
  }));
  await assertFails(revokedAdminDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").get());
});

test("Bulk billing batch records with item snapshots are accepted and immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("billingRecords")
      .doc("bulk_1")
      .set({
        businessId: "biz_alice",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        batchType: "BULK",
        itemCount: 3,
        items: [
          { productId: "p1", productName: "A", sku: "LP-000001", barcode: "LP-000001", barcodeFormat: "CODE_128", historicalPrice: 100, discountPercent: 0, quantity: 5 },
          { productId: "p2", productName: "B", sku: "LP-000002", barcode: "LP-000002", barcodeFormat: "CODE_128", historicalPrice: 200, discountPercent: 10, quantity: 10 },
          { productId: "p3", productName: "C", sku: "LP-000003", barcode: "LP-000003", barcodeFormat: "CODE_128", historicalPrice: 50, discountPercent: 0, quantity: 3 },
        ],
        productId: "bulk",
        productName: "Bulk Batch (3 items)",
        historicalPrice: 136.11,
        discountPercent: 0,
        quantity: 18,
        totalAmount: 2450,
        currency: "BDT",
        templateName: "Corporate Blue",
        widthMm: 50,
        heightMm: 30,
        layoutMode: "A4_GRID",
        pdfFileName: "bulk_1.pdf",
        createdBy: ALICE_UID,
        createdAt: pastDate(2000),
      })
  );
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice").collection("billingRecords").doc("bulk_1").update({ quantity: 1 })
  );
});

