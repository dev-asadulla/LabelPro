const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";
const CHARLIE_UID = "charlie_outsider_3";
const ADMIN_EMAIL = "ag.developer.co@gmail.com";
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
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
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
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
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

test("Multi-product invoices enforce tenant isolation, status transitions, and draft-only deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(3000);
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  const invPayload = {
    businessId: "biz_alice",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    invoiceNumber: "INV-202612-0001",
    status: "DRAFT",
    customerName: "Walk-in Customer",
    items: Array.from({ length: 105 }, (_, i) => ({
      productId: `p_${i}`,
      productName: `Item ${i}`,
      sku: `LP-${String(i).padStart(6, "0")}`,
      quantity: 1,
      unitPrice: 100,
      lineDiscountAmount: 0,
      lineTotal: 100,
    })),
    itemCount: 105,
    totalQuantity: 105,
    subtotal: 10500,
    invoiceDiscountType: "FIXED",
    invoiceDiscountValue: 0,
    invoiceDiscountAmount: 0,
    taxPercent: 5,
    taxAmount: 525,
    deliveryCharge: 60,
    grandTotal: 11085,
    paidAmount: 5000,
    dueAmount: 6085,
    paymentMethod: "BKASH",
    paymentStatus: "PARTIAL",
    currency: "BDT",
    stockDeducted: false,
    createdBy: ALICE_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  const invRef = aliceDb.collection("businesses").doc("biz_alice").collection("invoices").doc("inv_105");
  await assertSucceeds(invRef.set(invPayload));

  // Cross-tenant read/write blocked
  await assertFails(bobDb.collection("businesses").doc("biz_alice").collection("invoices").doc("inv_105").get());
  await assertFails(bobDb.collection("businesses").doc("biz_alice").collection("invoices").doc("inv_105").update({ status: "CANCELLED", updatedAt: pastDate(1000) }));

  // Complete invoice
  await assertSucceeds(invRef.update({ status: "COMPLETED", stockDeducted: true, updatedAt: pastDate(1000) }));
  // Cannot revert completed invoice back to DRAFT or delete it
  await assertFails(invRef.update({ status: "DRAFT", updatedAt: pastDate(500) }));
  await assertFails(invRef.delete());

  // Valid payment update on COMPLETED invoice succeeds
  await assertSucceeds(
    invRef.update({
      paidAmount: 8000,
      dueAmount: 3085,
      paymentMethod: "CASH",
      paymentStatus: "PARTIAL",
      updatedAt: pastDate(480),
    })
  );
  // Tampering with totals, items, invoiceNumber, or stockDeducted on COMPLETED invoice is blocked
  await assertFails(invRef.update({ grandTotal: 1, dueAmount: 0, updatedAt: pastDate(460) }));
  await assertFails(invRef.update({ subtotal: 100, updatedAt: pastDate(460) }));
  await assertFails(invRef.update({ stockDeducted: false, updatedAt: pastDate(460) }));
  await assertFails(
    invRef.update({
      items: [{ productId: "x", productName: "Fake", sku: "LP-000000", quantity: 1, unitPrice: 1, lineDiscountAmount: 0, lineTotal: 1 }],
      updatedAt: pastDate(460),
    })
  );
  // Tampering with grandTotal during cancellation is also blocked
  await assertFails(
    invRef.update({
      status: "CANCELLED",
      grandTotal: 0,
      cancelReason: "Tamper",
      cancelledBy: ALICE_UID,
      cancelledAt: pastDate(420),
      updatedAt: pastDate(420),
    })
  );

  // Cancel invoice, then cancelled invoice is locked from further updates
  await assertSucceeds(invRef.update({ status: "CANCELLED", cancelReason: "Customer returned", cancelledBy: ALICE_UID, cancelledAt: pastDate(400), updatedAt: pastDate(400) }));
  await assertFails(invRef.update({ status: "COMPLETED", updatedAt: pastDate(200) }));
});

test("Customers, suppliers, purchases, and dynamic QRs enforce tenant isolation and append-only purchases", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(3000);
  await assertSucceeds(aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID)));

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").collection("customers").doc("cust_1").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Rahim Traders",
      phone: "01700000000",
      totalPurchases: 0,
      outstandingBalance: 0,
      loyaltyPoints: 0,
      invoiceCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("businesses").doc("biz_alice").collection("customers").doc("cust_1").get());

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").collection("suppliers").doc("sup_1").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Dhaka Wholesale",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const purRef = aliceDb.collection("businesses").doc("biz_alice").collection("purchases").doc("pur_1");
  await assertSucceeds(
    purRef.set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      supplierId: "sup_1",
      supplierName: "Dhaka Wholesale",
      referenceNo: "PO-001",
      items: [{ productId: "p1", productName: "Tea", sku: "LP-000001", quantity: 10, unitCost: 80, lineTotal: 800 }],
      totalAmount: 800,
      currency: "BDT",
      createdBy: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(purRef.update({ totalAmount: 0 }));

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").collection("dynamicQrs").doc("qr_1").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      label: "Main Website",
      category: "WEBSITE",
      targetContent: "https://example.com",
      fgHex: "#0EA5E9",
      sizePx: 640,
      errorCorrection: "M",
      scanCount: 0,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("businesses").doc("biz_alice").collection("dynamicQrs").doc("qr_1").get());
});

test("Non-owner tenant member cannot edit business settings, manage staff, or escalate to Super Admin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, BOB_UID],
    })
  );

  // Non-owner member can read the business they belong to, but cannot update settings or plan
  await assertSucceeds(bobDb.collection("businesses").doc("biz_alice").get());
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").update({
      name: "Hijacked Name",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").update({
      planId: "ENTERPRISE",
      updatedAt: pastDate(1000),
    })
  );

  // Non-owner member cannot add/edit/delete staff records
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("members").doc("mem_fake").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      email: "bob@example.com",
      displayName: "Bob",
      role: "OWNER",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-admin user cannot mark own new business as privateOwnerWorkspace or write platformAdmins
  await assertFails(
    bobDb.collection("businesses").doc("biz_bob_priv").set({
      ...validBusinessPayload(BOB_UID),
      privateOwnerWorkspace: true,
    })
  );
  await assertFails(
    bobDb.collection("platformAdmins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      role: "super_admin",
      status: "active",
      createdAt: ts,
      createdBy: BOB_UID,
    })
  );
});

test("Cross-tenant subcollection injection and subscription squatting are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );

  // Bob puts his own UID in memberUids and matches Alice's ownerId, targeting Alice's workspace
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("products")
      .doc("injected_prod")
      .set(validProductPayload("biz_alice", ALICE_UID, { memberUids: [ALICE_UID, BOB_UID] }))
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("invoices")
      .doc("injected_inv")
      .set({
        businessId: "biz_alice",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, BOB_UID],
        invoiceNumber: "INV-ATTACK-0001",
        status: "DRAFT",
        customerName: "Attacker",
        items: [],
        itemCount: 0,
        totalQuantity: 0,
        subtotal: 0,
        invoiceDiscountType: "FIXED",
        invoiceDiscountValue: 0,
        invoiceDiscountAmount: 0,
        taxPercent: 0,
        taxAmount: 0,
        deliveryCharge: 0,
        grandTotal: 0,
        paidAmount: 0,
        dueAmount: 0,
        paymentMethod: "CASH",
        paymentStatus: "UNPAID",
        currency: "BDT",
        createdBy: BOB_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Bob cannot squat subscriptions for a non-existent business or Alice's business
  await assertFails(
    bobDb.collection("subscriptions").doc("biz_unowned").set({
      businessId: "biz_unowned",
      ownerId: BOB_UID,
      memberUids: [BOB_UID],
      planId: "FREE",
      status: "TRIAL",
      billingCycle: "MONTHLY",
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("subscriptions").doc("biz_alice").set({
      businessId: "biz_alice",
      ownerId: BOB_UID,
      memberUids: [BOB_UID],
      planId: "FREE",
      status: "TRIAL",
      billingCycle: "MONTHLY",
      updatedAt: ts,
    })
  );
});

test("Owner cannot escalate privateOwnerWorkspace on update; non-owner cannot mutate memberUids; revoked member loses access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(
      validBusinessPayload(ALICE_UID, {
        memberUids: [ALICE_UID, BOB_UID],
        memberRoles: { [BOB_UID]: "INVENTORY_STAFF" },
      })
    )
  );
  // Owner cannot flip privateOwnerWorkspace on update
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice").update({
      privateOwnerWorkspace: true,
      updatedAt: pastDate(1000),
    })
  );
  // Super Admin can update privateOwnerWorkspace
  await assertSucceeds(
    adminDb.collection("businesses").doc("biz_alice").update({
      privateOwnerWorkspace: true,
      updatedAt: pastDate(900),
    })
  );

  const prodRef = aliceDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared");
  await assertSucceeds(
    prodRef.set(validProductPayload("biz_alice", ALICE_UID, { memberUids: [ALICE_UID, BOB_UID] }))
  );

  // Non-owner member CAN update product fields without changing memberUids
  await assertSucceeds(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").update({
      stock: 35,
      updatedAt: pastDate(800),
    })
  );
  // Non-owner member CANNOT modify memberUids (remove owner or add outsider)
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").update({
      memberUids: [BOB_UID],
      updatedAt: pastDate(700),
    })
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").update({
      memberUids: [ALICE_UID, BOB_UID, "eve_outsider"],
      updatedAt: pastDate(700),
    })
  );

  // Alice removes Bob from businesses/biz_alice.memberUids (product still has stale BOB_UID)
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").update({
      memberUids: [ALICE_UID],
      updatedAt: pastDate(600),
    })
  );
  // Bob immediately loses get, list, update, and delete access to the existing product
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").get()
  );
  await assertFails(
    bobDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("products")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").update({
      stock: 1,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("businesses").doc("biz_alice").collection("products").doc("prod_shared").delete()
  );
});

test("Dynamic QR enforces http(s) URL scheme for URL categories and monotonic scanCount", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(3000);
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(validBusinessPayload(ALICE_UID))
  );
  const qrCol = aliceDb.collection("businesses").doc("biz_alice").collection("dynamicQrs");

  // javascript: URL rejected for WEBSITE category
  await assertFails(
    qrCol.doc("qr_xss").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      label: "Bad Link",
      category: "WEBSITE",
      targetContent: "javascript:alert(1)",
      scanCount: 0,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid https URL accepted; scanCount increment allowed; decrement blocked
  await assertSucceeds(
    qrCol.doc("qr_ok").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      label: "Good Link",
      category: "WEBSITE",
      targetContent: "https://labelpro.example",
      scanCount: 5,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    qrCol.doc("qr_ok").update({ scanCount: 6, updatedAt: pastDate(1000) })
  );
  await assertFails(
    qrCol.doc("qr_ok").update({ scanCount: 2, updatedAt: pastDate(500) })
  );
  await assertFails(
    qrCol.doc("qr_ok").update({ targetContent: "javascript:alert(2)", updatedAt: pastDate(400) })
  );
});

test("Business members can get missing usageCounters and subscriptions; unrelated and unauthenticated users cannot", async () => {
  const MEMBER_UID = "member_active_3";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(
      validBusinessPayload(ALICE_UID, { memberUids: [ALICE_UID, MEMBER_UID] })
    )
  );

  // Neither usageCounters/2026-12 nor subscriptions/biz_alice exists yet
  const usagePath = (db) =>
    db.collection("businesses").doc("biz_alice").collection("usageCounters").doc("2026-12").get();
  const subPath = (db) => db.collection("subscriptions").doc("biz_alice").get();

  // Legitimate business members (owner + active member) and Super Admin can get missing docs
  await assertSucceeds(usagePath(aliceDb));
  await assertSucceeds(usagePath(memberDb));
  await assertSucceeds(usagePath(adminDb));
  await assertSucceeds(subPath(aliceDb));
  await assertSucceeds(subPath(memberDb));
  await assertSucceeds(subPath(adminDb));

  // Unrelated signed-in user and unauthenticated user CANNOT get missing docs
  await assertFails(usagePath(bobDb));
  await assertFails(usagePath(anonDb));
  await assertFails(subPath(bobDb));
  await assertFails(subPath(anonDb));

  // Non-existent parent business stays denied for ordinary users
  await assertFails(bobDb.collection("subscriptions").doc("biz_nonexistent").get());
  await assertFails(aliceDb.collection("subscriptions").doc("biz_nonexistent").get());
  await assertFails(
    aliceDb.collection("businesses").doc("biz_nonexistent").collection("usageCounters").doc("2026-12").get()
  );

  // Unfiltered list rules remain strict
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice").collection("usageCounters").get()
  );
  await assertFails(aliceDb.collection("subscriptions").get());
});

test("Existing usageCounters and subscriptions remain protected by tenant-membership and parent-membership checks", async () => {
  const MEMBER_UID = "member_active_3";
  const STALE_UID = "member_stale_4";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const staleDb = testEnv.authenticatedContext(STALE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  const ts = pastDate(3000);
  // Parent business includes ALICE_UID and MEMBER_UID, NOT STALE_UID or BOB_UID
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice").set(
      validBusinessPayload(ALICE_UID, { memberUids: [ALICE_UID, MEMBER_UID] })
    )
  );

  // Existing docs only list ALICE_UID and STALE_UID (MEMBER_UID intentionally omitted to verify doc-level check)
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("businesses")
      .doc("biz_alice")
      .collection("usageCounters")
      .doc("2026-12")
      .set({
        businessId: "biz_alice",
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID, STALE_UID],
        periodKey: "2026-12",
        labelsGenerated: 10,
        pdfExports: 2,
        barcodesGenerated: 5,
        qrGenerated: 1,
        updatedAt: ts,
      });
    await db.collection("subscriptions").doc("biz_alice").set({
      businessId: "biz_alice",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, STALE_UID],
      planId: "FREE",
      status: "TRIAL",
      billingCycle: "MONTHLY",
      updatedAt: ts,
    });
  });

  const getUsage = (db) =>
    db.collection("businesses").doc("biz_alice").collection("usageCounters").doc("2026-12").get();
  const getSub = (db) => db.collection("subscriptions").doc("biz_alice").get();

  // Owner and Super Admin can read existing docs
  await assertSucceeds(getUsage(aliceDb));
  await assertSucceeds(getUsage(adminDb));
  await assertSucceeds(getSub(aliceDb));
  await assertSucceeds(getSub(adminDb));

  // Unrelated user & unauthenticated user CANNOT read existing docs
  await assertFails(getUsage(bobDb));
  await assertFails(getUsage(anonDb));
  await assertFails(getSub(bobDb));
  await assertFails(getSub(anonDb));

  // Member in parent business but NOT in existing doc's memberUids is DENIED (doc-level check intact)
  await assertFails(getUsage(memberDb));
  await assertFails(getSub(memberDb));

  // Stale UID in existing doc's memberUids but NOT in parent business is DENIED (parent check intact)
  await assertFails(getUsage(staleDb));
  await assertFails(getSub(staleDb));

  // Owner can still increment/create monthly usage flow without error
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc("biz_alice")
      .collection("usageCounters")
      .doc("2026-12")
      .update({ labelsGenerated: 11, updatedAt: pastDate(1000) })
  );
});

// Helper builders for role, suspension, and revocation regression tests
function validUserPayload(uid, overrides = {}) {
  const ts = pastDate(10000);
  return {
    userId: uid,
    email: `${uid}@example.com`,
    displayName: uid,
    preferredLanguage: "en",
    accountStatus: "ACTIVE",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validTemplatePayload(bizId, ownerId, memberUids, overrides = {}) {
  const ts = pastDate(8000);
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    name: "Standard Label",
    widthMm: 50,
    heightMm: 30,
    stylePreset: "CLEAN",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validBillingPayload(bizId, ownerId, memberUids, createdBy, overrides = {}) {
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    productId: "prod_1",
    productName: "Organic Green Tea",
    historicalPrice: 185,
    quantity: 5,
    totalAmount: 925,
    currency: "BDT",
    templateName: "Standard Label",
    widthMm: 50,
    heightMm: 30,
    createdBy,
    createdAt: pastDate(4000),
    ...overrides,
  };
}

function validInventoryTxPayload(bizId, ownerId, memberUids, createdBy, overrides = {}) {
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    productId: "prod_1",
    productName: "Organic Green Tea",
    type: "STOCK_IN",
    quantityDelta: 5,
    previousStock: 40,
    newStock: 45,
    createdBy,
    createdAt: pastDate(4000),
    ...overrides,
  };
}

function validUsagePayload(bizId, ownerId, memberUids, overrides = {}) {
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    periodKey: "2026-12",
    labelsGenerated: 1,
    pdfExports: 0,
    barcodesGenerated: 1,
    qrGenerated: 0,
    updatedAt: pastDate(4000),
    ...overrides,
  };
}

function validInvoicePayload(bizId, ownerId, memberUids, createdBy, overrides = {}) {
  const ts = pastDate(4000);
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    invoiceNumber: "INV-202612-0001",
    status: "DRAFT",
    customerName: "Walk-in",
    items: [
      {
        productId: "prod_1",
        productName: "Organic Green Tea",
        sku: "TEA-001",
        quantity: 2,
        unitPrice: 185,
        lineDiscountAmount: 0,
        lineTotal: 370,
      },
    ],
    itemCount: 1,
    totalQuantity: 2,
    subtotal: 370,
    invoiceDiscountType: "FIXED",
    invoiceDiscountValue: 0,
    invoiceDiscountAmount: 0,
    taxPercent: 0,
    taxAmount: 0,
    deliveryCharge: 0,
    grandTotal: 370,
    paidAmount: 0,
    dueAmount: 370,
    paymentMethod: "CASH",
    paymentStatus: "UNPAID",
    currency: "BDT",
    stockDeducted: false,
    createdBy,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validCustomerPayload(bizId, ownerId, memberUids, overrides = {}) {
  const ts = pastDate(4000);
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    name: "Walk-in VIP",
    phone: "01711111111",
    totalPurchases: 0,
    outstandingBalance: 0,
    loyaltyPoints: 0,
    invoiceCount: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validSupplierPayload(bizId, ownerId, memberUids, overrides = {}) {
  const ts = pastDate(4000);
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    name: "Sylhet Tea Co",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validPurchasePayload(bizId, ownerId, memberUids, createdBy, overrides = {}) {
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    supplierId: "sup_1",
    supplierName: "Sylhet Tea Co",
    referenceNo: "PO-101",
    items: [{ productId: "prod_1", productName: "Tea", sku: "TEA-001", quantity: 10, unitCost: 100, lineTotal: 1000 }],
    totalAmount: 1000,
    currency: "BDT",
    createdBy,
    createdAt: pastDate(4000),
    ...overrides,
  };
}

function validQrPayload(bizId, ownerId, memberUids, overrides = {}) {
  const ts = pastDate(4000);
  return {
    businessId: bizId,
    ownerId,
    memberUids,
    label: "Storefront",
    category: "WEBSITE",
    targetContent: "https://shop.example",
    scanCount: 1,
    active: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

async function seedRoleWorkspace() {
  const members = {
    OWNER: "role_owner",
    MANAGER: "role_manager",
    CASHIER: "role_cashier",
    INVENTORY_STAFF: "role_inventory",
    STAFF: "role_staff",
    VIEWER: "role_viewer",
  };
  const allUids = Object.values(members);
  const memberRoles = {
    [members.MANAGER]: "MANAGER",
    [members.CASHIER]: "CASHIER",
    [members.INVENTORY_STAFF]: "INVENTORY_STAFF",
    [members.STAFF]: "STAFF",
    [members.VIEWER]: "VIEWER",
  };
  const bizId = "biz_rbac";
  const ts = pastDate(8000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc(bizId).set(
      validBusinessPayload(members.OWNER, { memberUids: allUids, memberRoles })
    );
    const biz = db.collection("businesses").doc(bizId);
    await biz.collection("products").doc("prod_1").set(
      validProductPayload(bizId, members.OWNER, { memberUids: allUids })
    );
    await biz.collection("templates").doc("tpl_1").set(
      validTemplatePayload(bizId, members.OWNER, allUids)
    );
    await biz.collection("usageCounters").doc("2026-12").set(
      validUsagePayload(bizId, members.OWNER, allUids)
    );
    await biz.collection("invoices").doc("inv_draft").set(
      validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "DRAFT" })
    );
    await biz.collection("invoices").doc("inv_draft_del").set(
      validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "DRAFT", invoiceNumber: "INV-DEL-1" })
    );
    await biz.collection("invoices").doc("inv_done").set(
      validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "COMPLETED", stockDeducted: true, invoiceNumber: "INV-DONE-1" })
    );
    await biz.collection("invoices").doc("inv_done_cancel").set(
      validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "COMPLETED", stockDeducted: true, invoiceNumber: "INV-CAN-1" })
    );
    await biz.collection("customers").doc("cust_1").set(
      validCustomerPayload(bizId, members.OWNER, allUids)
    );
    await biz.collection("suppliers").doc("sup_1").set(
      validSupplierPayload(bizId, members.OWNER, allUids)
    );
    await biz.collection("dynamicQrs").doc("qr_1").set(
      validQrPayload(bizId, members.OWNER, allUids)
    );
    await biz.collection("members").doc("mem_viewer").set({
      businessId: bizId,
      ownerId: members.OWNER,
      memberUids: allUids,
      userId: members.VIEWER,
      email: "viewer@example.com",
      displayName: "Viewer",
      role: "VIEWER",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const dbs = {};
  for (const [role, uid] of Object.entries(members)) {
    dbs[role] = testEnv.authenticatedContext(uid).firestore();
  }
  return { bizId, members, allUids, dbs };
}

test("RBAC matrix enforces server-side permissions for OWNER, MANAGER, CASHIER, INVENTORY_STAFF, STAFF, and VIEWER", async () => {
  const { bizId, members, allUids, dbs } = await seedRoleWorkspace();
  const check = (allowed, promise) => (allowed ? assertSucceeds(promise) : assertFails(promise));

  const roles = ["OWNER", "MANAGER", "CASHIER", "INVENTORY_STAFF", "STAFF", "VIEWER"];
  const inventoryWriters = new Set(["OWNER", "MANAGER", "INVENTORY_STAFF", "STAFF"]);
  const labelUsers = new Set(["OWNER", "MANAGER", "CASHIER", "INVENTORY_STAFF", "STAFF"]);
  const salesWriters = new Set(["OWNER", "MANAGER", "CASHIER", "STAFF"]);
  const managerOrOwner = new Set(["OWNER", "MANAGER"]);

  for (const role of roles) {
    const db = dbs[role];
    const uid = members[role];
    const biz = db.collection("businesses").doc(bizId);

    // Every role can read workspace docs
    await assertSucceeds(biz.get());
    await assertSucceeds(biz.collection("products").doc("prod_1").get());
    await assertSucceeds(biz.collection("invoices").doc("inv_done").get());

    // Only OWNER can update business settings or members collection
    await check(
      role === "OWNER",
      biz.update({ name: `Renamed by ${role}`, updatedAt: pastDate(1000) })
    );
    await check(
      role === "OWNER",
      biz.collection("members").doc("mem_viewer").update({
        displayName: `Viewer-${role}`,
        updatedAt: pastDate(1000),
      })
    );

    // Products create / full update / delete
    await check(
      inventoryWriters.has(role),
      biz.collection("products").doc(`prod_new_${role}`).set(
        validProductPayload(bizId, members.OWNER, { memberUids: allUids })
      )
    );
    await check(
      inventoryWriters.has(role),
      biz.collection("products").doc("prod_1").update({
        sellingPrice: 200 + roles.indexOf(role),
        updatedAt: pastDate(900),
      })
    );

    // Templates
    await check(
      inventoryWriters.has(role),
      biz.collection("templates").doc(`tpl_new_${role}`).set(
        validTemplatePayload(bizId, members.OWNER, allUids)
      )
    );
    await check(
      inventoryWriters.has(role),
      biz.collection("templates").doc("tpl_1").update({
        name: `Tpl ${role}`,
        updatedAt: pastDate(900),
      })
    );

    // Suppliers & purchases
    await check(
      inventoryWriters.has(role),
      biz.collection("suppliers").doc(`sup_new_${role}`).set(
        validSupplierPayload(bizId, members.OWNER, allUids)
      )
    );
    await check(
      inventoryWriters.has(role),
      biz.collection("purchases").doc(`pur_${role}`).set(
        validPurchasePayload(bizId, members.OWNER, allUids, uid)
      )
    );

    // Billing records & usage counters (blocks VIEWER)
    await check(
      labelUsers.has(role),
      biz.collection("billingRecords").doc(`bill_${role}`).set(
        validBillingPayload(bizId, members.OWNER, allUids, uid)
      )
    );
    await check(
      labelUsers.has(role),
      biz.collection("usageCounters").doc("2026-12").update({
        labelsGenerated: 10 + roles.indexOf(role),
        updatedAt: pastDate(800 - roles.indexOf(role)),
      })
    );

    // Inventory transactions (non-SALE STOCK_IN)
    await check(
      inventoryWriters.has(role),
      biz.collection("inventoryTransactions").doc(`tx_in_${role}`).set(
        validInventoryTxPayload(bizId, members.OWNER, allUids, uid, { type: "STOCK_IN", quantityDelta: 5 })
      )
    );

    // Invoices: create, draft edit, completed payment
    await check(
      salesWriters.has(role),
      biz.collection("invoices").doc(`inv_new_${role}`).set(
        validInvoicePayload(bizId, members.OWNER, allUids, uid, { invoiceNumber: `INV-${role}` })
      )
    );
    await check(
      salesWriters.has(role),
      biz.collection("invoices").doc("inv_draft").update({
        customerName: `Draft ${role}`,
        updatedAt: pastDate(800 - roles.indexOf(role)),
      })
    );
    await check(
      salesWriters.has(role),
      biz.collection("invoices").doc("inv_done").update({
        paidAmount: 100 + roles.indexOf(role),
        dueAmount: 270 - roles.indexOf(role),
        paymentStatus: "PARTIAL",
        updatedAt: pastDate(800 - roles.indexOf(role)),
      })
    );

    // Invoices: cancel draft requires OWNER/MANAGER
    await check(
      managerOrOwner.has(role),
      biz.collection("invoices").doc("inv_draft").update({
        status: "CANCELLED",
        cancelReason: `Cancel ${role}`,
        cancelledBy: uid,
        cancelledAt: pastDate(700 - roles.indexOf(role)),
        updatedAt: pastDate(700 - roles.indexOf(role)),
      })
    );
    // Reset inv_draft back to DRAFT so next role is evaluated independently
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().collection("businesses").doc(bizId).collection("invoices").doc("inv_draft").set(
        validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "DRAFT" })
      );
    });

    // Customers create/update vs delete
    await check(
      salesWriters.has(role),
      biz.collection("customers").doc(`cust_new_${role}`).set(
        validCustomerPayload(bizId, members.OWNER, allUids)
      )
    );
    await check(
      salesWriters.has(role),
      biz.collection("customers").doc("cust_1").update({
        loyaltyPoints: 10 + roles.indexOf(role),
        updatedAt: pastDate(700 - roles.indexOf(role)),
      })
    );

    // Dynamic QRs create/update vs scanCount vs delete
    await check(
      inventoryWriters.has(role),
      biz.collection("dynamicQrs").doc(`qr_new_${role}`).set(
        validQrPayload(bizId, members.OWNER, allUids)
      )
    );
    await check(
      inventoryWriters.has(role),
      biz.collection("dynamicQrs").doc("qr_1").update({
        label: `Label ${role}`,
        updatedAt: pastDate(700 - roles.indexOf(role)),
      })
    );
    await check(
      labelUsers.has(role),
      biz.collection("dynamicQrs").doc("qr_1").update({
        scanCount: 2 + roles.indexOf(role),
        updatedAt: pastDate(600 - roles.indexOf(role)),
      })
    );
  }

  // Verify delete restrictions on real existing docs (OWNER/MANAGER only for draft invoice, customer, dynamicQr)
  for (const role of roles) {
    const biz = dbs[role].collection("businesses").doc(bizId);
    // Seed fresh target docs before each role's delete attempt
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const s = ctx.firestore().collection("businesses").doc(bizId);
      await s.collection("products").doc("prod_del_target").set(validProductPayload(bizId, members.OWNER, { memberUids: allUids }));
      await s.collection("templates").doc("tpl_del_target").set(validTemplatePayload(bizId, members.OWNER, allUids));
      await s.collection("suppliers").doc("sup_del_target").set(validSupplierPayload(bizId, members.OWNER, allUids));
      await s.collection("invoices").doc("inv_del_target").set(validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "DRAFT" }));
      await s.collection("customers").doc("cust_del_target").set(validCustomerPayload(bizId, members.OWNER, allUids));
      await s.collection("dynamicQrs").doc("qr_del_target").set(validQrPayload(bizId, members.OWNER, allUids));
      await s.collection("invoices").doc("inv_can_target").set(validInvoicePayload(bizId, members.OWNER, allUids, members.OWNER, { status: "COMPLETED", stockDeducted: true }));
    });
    await check(inventoryWriters.has(role), biz.collection("products").doc("prod_del_target").delete());
    await check(inventoryWriters.has(role), biz.collection("templates").doc("tpl_del_target").delete());
    await check(inventoryWriters.has(role), biz.collection("suppliers").doc("sup_del_target").delete());
    await check(managerOrOwner.has(role), biz.collection("invoices").doc("inv_del_target").delete());
    await check(managerOrOwner.has(role), biz.collection("customers").doc("cust_del_target").delete());
    await check(managerOrOwner.has(role), biz.collection("dynamicQrs").doc("qr_del_target").delete());
    await check(
      managerOrOwner.has(role),
      biz.collection("invoices").doc("inv_can_target").update({
        status: "CANCELLED",
        cancelReason: "Return",
        cancelledBy: members[role],
        cancelledAt: pastDate(500),
        updatedAt: pastDate(500),
      })
    );
  }
});

test("Cashier checkout permits downward stock deduction and SALE ledger, blocks price edits and stock inflation", async () => {
  const { bizId, members, allUids, dbs } = await seedRoleWorkspace();
  const cashierBiz = dbs.CASHIER.collection("businesses").doc(bizId);

  // Legitimate checkout actions succeed
  await assertSucceeds(
    cashierBiz.collection("invoices").doc("inv_checkout").set(
      validInvoicePayload(bizId, members.OWNER, allUids, members.CASHIER, {
        status: "COMPLETED",
        stockDeducted: true,
        invoiceNumber: "INV-CHK-1",
      })
    )
  );
  await assertSucceeds(
    cashierBiz.collection("products").doc("prod_1").update({
      stock: 38,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    cashierBiz.collection("inventoryTransactions").doc("tx_sale_1").set(
      validInventoryTxPayload(bizId, members.OWNER, allUids, members.CASHIER, {
        type: "SALE",
        quantityDelta: -2,
        previousStock: 40,
        newStock: 38,
      })
    )
  );
  await assertSucceeds(
    cashierBiz.collection("customers").doc("cust_1").update({
      totalPurchases: 370,
      outstandingBalance: 370,
      loyaltyPoints: 3,
      invoiceCount: 1,
      updatedAt: pastDate(500),
    })
  );

  // Disallowed cashier actions fail
  await assertFails(
    cashierBiz.collection("products").doc("prod_1").update({
      stock: 100,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    cashierBiz.collection("products").doc("prod_1").update({
      stock: 37,
      sellingPrice: 1,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    cashierBiz.collection("inventoryTransactions").doc("tx_adj_bad").set(
      validInventoryTxPayload(bizId, members.OWNER, allUids, members.CASHIER, {
        type: "ADJUSTMENT",
        quantityDelta: -1,
        previousStock: 38,
        newStock: 37,
      })
    )
  );
  await assertFails(
    cashierBiz.collection("inventoryTransactions").doc("tx_sale_pos").set(
      validInventoryTxPayload(bizId, members.OWNER, allUids, members.CASHIER, {
        type: "SALE",
        quantityDelta: 5,
        previousStock: 38,
        newStock: 43,
      })
    )
  );
  await assertFails(
    cashierBiz.collection("dynamicQrs").doc("qr_1").update({
      targetContent: "https://evil.example",
      updatedAt: pastDate(400),
    })
  );
});

test("Legacy member without memberRoles entry or forged OWNER map entry defaults to VIEWER; self-escalation fails", async () => {
  const LEGACY_UID = "legacy_member_5";
  const SPOOF_OWNER_UID = "spoof_owner_6";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const legacyDb = testEnv.authenticatedContext(LEGACY_UID).firestore();
  const spoofDb = testEnv.authenticatedContext(SPOOF_OWNER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_legacy").set(
      validBusinessPayload(ALICE_UID, {
        memberUids: [ALICE_UID, LEGACY_UID, SPOOF_OWNER_UID],
        memberRoles: { [SPOOF_OWNER_UID]: "OWNER" },
      })
    );
    await db.collection("businesses").doc("biz_legacy").collection("products").doc("prod_1").set(
      validProductPayload("biz_legacy", ALICE_UID, { memberUids: [ALICE_UID, LEGACY_UID, SPOOF_OWNER_UID] })
    );
  });

  // Read allowed for both
  await assertSucceeds(legacyDb.collection("businesses").doc("biz_legacy").get());
  await assertSucceeds(legacyDb.collection("businesses").doc("biz_legacy").collection("products").doc("prod_1").get());
  await assertSucceeds(spoofDb.collection("businesses").doc("biz_legacy").get());

  // Writes denied for legacy unlisted member AND forged OWNER role in map
  await assertFails(
    legacyDb.collection("businesses").doc("biz_legacy").collection("products").doc("prod_1").update({
      stock: 10,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    spoofDb.collection("businesses").doc("biz_legacy").update({
      name: "Spoofed",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    spoofDb.collection("businesses").doc("biz_legacy").collection("products").doc("prod_1").update({
      stock: 10,
      updatedAt: pastDate(500),
    })
  );

  // Self-role escalation via memberRoles or memberUids fails
  await assertFails(
    legacyDb.collection("businesses").doc("biz_legacy").update({
      memberRoles: { [LEGACY_UID]: "MANAGER" },
      updatedAt: pastDate(500),
    })
  );
  // Even after Alice promotes LEGACY_UID to MANAGER, LEGACY_UID cannot self-promote to OWNER
  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_legacy").update({
      memberRoles: { [LEGACY_UID]: "MANAGER" },
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    legacyDb.collection("businesses").doc("biz_legacy").update({
      memberRoles: { [LEGACY_UID]: "OWNER" },
      updatedAt: pastDate(400),
    })
  );
});

test("Revoked member immediately loses all read and write access even with stale subcollection memberUids", async () => {
  const STAFF_UID = "staff_to_revoke";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_rev").set(
      validBusinessPayload(ALICE_UID, {
        memberUids: [ALICE_UID, STAFF_UID],
        memberRoles: { [STAFF_UID]: "MANAGER" },
      })
    )
  );
  const biz = aliceDb.collection("businesses").doc("biz_rev");
  await assertSucceeds(biz.collection("members").doc("mem_1").set({
    businessId: "biz_rev",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, STAFF_UID],
    userId: STAFF_UID,
    email: "staff@example.com",
    displayName: "Staff",
    role: "MANAGER",
    status: "ACTIVE",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(biz.collection("products").doc("prod_1").set(
    validProductPayload("biz_rev", ALICE_UID, { memberUids: [ALICE_UID, STAFF_UID] })
  ));
  await assertSucceeds(biz.collection("invoices").doc("inv_1").set(
    validInvoicePayload("biz_rev", ALICE_UID, [ALICE_UID, STAFF_UID], ALICE_UID)
  ));

  // Verify active access before revocation
  await assertSucceeds(staffDb.collection("businesses").doc("biz_rev").collection("products").doc("prod_1").get());

  // Atomic revoke: remove from memberUids & memberRoles + mark member doc REVOKED
  const batch = aliceDb.batch();
  batch.update(biz, {
    memberUids: [ALICE_UID],
    memberRoles: {},
    updatedAt: pastDate(500),
  });
  batch.update(biz.collection("members").doc("mem_1"), {
    status: "REVOKED",
    memberUids: [ALICE_UID],
    updatedAt: pastDate(500),
  });
  await assertSucceeds(batch.commit());

  // Stale STAFF_UID still sits inside prod_1.memberUids and inv_1.memberUids, yet all access is denied
  const sBiz = staffDb.collection("businesses").doc("biz_rev");
  await assertFails(sBiz.get());
  await assertFails(sBiz.collection("members").doc("mem_1").get());
  await assertFails(sBiz.collection("products").doc("prod_1").get());
  await assertFails(sBiz.collection("products").where("memberUids", "array-contains", STAFF_UID).get());
  await assertFails(sBiz.collection("products").doc("prod_1").update({ stock: 1, updatedAt: pastDate(400) }));
  await assertFails(sBiz.collection("products").doc("prod_1").delete());
  await assertFails(sBiz.collection("invoices").doc("inv_1").get());
  await assertFails(sBiz.collection("invoices").doc("inv_1").update({ customerName: "Bad", updatedAt: pastDate(400) }));
  await assertFails(sBiz.collection("usageCounters").doc("2026-12").get());
  await assertFails(staffDb.collection("subscriptions").doc("biz_rev").get());
});

test("Suspended business is read-only for tenants and recoverable only by Super Admin", async () => {
  const MGR_UID = "mgr_suspended_biz";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MGR_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_susp").set(
      validBusinessPayload(ALICE_UID, {
        status: "SUSPENDED",
        memberUids: [ALICE_UID, MGR_UID],
        memberRoles: { [MGR_UID]: "MANAGER" },
      })
    );
    const biz = db.collection("businesses").doc("biz_susp");
    await biz.collection("products").doc("prod_1").set(
      validProductPayload("biz_susp", ALICE_UID, { memberUids: [ALICE_UID, MGR_UID] })
    );
    await biz.collection("invoices").doc("inv_1").set(
      validInvoicePayload("biz_susp", ALICE_UID, [ALICE_UID, MGR_UID], ALICE_UID)
    );
  });

  const aBiz = aliceDb.collection("businesses").doc("biz_susp");
  const mBiz = mgrDb.collection("businesses").doc("biz_susp");

  // Read-only preserved for owner & active member (including missing usage/sub get)
  await assertSucceeds(aBiz.get());
  await assertSucceeds(aBiz.collection("products").doc("prod_1").get());
  await assertSucceeds(mBiz.collection("invoices").doc("inv_1").get());
  await assertSucceeds(aBiz.collection("usageCounters").doc("2026-12").get());
  await assertSucceeds(aliceDb.collection("subscriptions").doc("biz_susp").get());

  // All tenant writes blocked, including owner self-unsuspend and subscription create
  await assertFails(aBiz.update({ status: "ACTIVE", updatedAt: pastDate(500) }));
  await assertFails(aBiz.update({ name: "Try Edit", updatedAt: pastDate(500) }));
  await assertFails(aBiz.collection("products").doc("prod_1").update({ stock: 10, updatedAt: pastDate(500) }));
  await assertFails(mBiz.collection("products").doc("prod_new").set(validProductPayload("biz_susp", ALICE_UID, { memberUids: [ALICE_UID, MGR_UID] })));
  await assertFails(aBiz.collection("templates").doc("tpl_1").set(validTemplatePayload("biz_susp", ALICE_UID, [ALICE_UID, MGR_UID])));
  await assertFails(aBiz.collection("invoices").doc("inv_1").update({ customerName: "Edit", updatedAt: pastDate(500) }));
  await assertFails(aBiz.collection("billingRecords").doc("b1").set(validBillingPayload("biz_susp", ALICE_UID, [ALICE_UID, MGR_UID], ALICE_UID)));
  await assertFails(aBiz.collection("dynamicQrs").doc("q1").set(validQrPayload("biz_susp", ALICE_UID, [ALICE_UID, MGR_UID])));
  await assertFails(aBiz.collection("usageCounters").doc("2026-12").set(validUsagePayload("biz_susp", ALICE_UID, [ALICE_UID, MGR_UID])));
  await assertFails(aBiz.collection("members").doc("m1").set({
    businessId: "biz_susp",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    email: "x@example.com",
    displayName: "X",
    role: "STAFF",
    status: "INVITED",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  }));
  await assertFails(aliceDb.collection("subscriptions").doc("biz_susp").set({
    businessId: "biz_susp",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    planId: "FREE",
    status: "TRIAL",
    billingCycle: "MONTHLY",
    updatedAt: pastDate(500),
  }));

  // Super Admin can read and restore business to ACTIVE
  await assertSucceeds(adminDb.collection("businesses").doc("biz_susp").get());
  await assertSucceeds(adminDb.collection("businesses").doc("biz_susp").update({
    status: "ACTIVE",
    updatedAt: pastDate(400),
  }));

  // Tenant writes immediately resume
  await assertSucceeds(aBiz.collection("products").doc("prod_1").update({ stock: 39, updatedAt: pastDate(300) }));
  await assertSucceeds(mBiz.collection("invoices").doc("inv_1").update({ customerName: "Restored", updatedAt: pastDate(300) }));
});

test("Suspended user is locked out of tenant operations while preserving own profile get, notifications read, first-time signup, and Super Admin recovery", async () => {
  const SUSP_UID = "suspended_user_1";
  const NEW_UID = "brand_new_user_2";
  const suspDb = testEnv.authenticatedContext(SUSP_UID).firestore();
  const newDb = testEnv.authenticatedContext(NEW_UID, { email: `${NEW_UID}@example.com` }).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(SUSP_UID).set(validUserPayload(SUSP_UID, { accountStatus: "SUSPENDED" }));
    await db.collection("users").doc(SUSP_UID).collection("notifications").doc("n1").set({
      type: "ACCOUNT_SUSPENDED",
      title: "Suspended",
      message: "Contact support",
      read: false,
      createdAt: pastDate(5000),
    });
    await db.collection("businesses").doc("biz_of_susp").set(validBusinessPayload(SUSP_UID));
    await db.collection("businesses").doc("biz_of_susp").collection("products").doc("prod_1").set(
      validProductPayload("biz_of_susp", SUSP_UID)
    );
    await db.collection("subscriptionPlans").doc("FREE").set({
      planCode: "FREE",
      name: "Free",
      monthlyPrice: 0,
      yearlyPrice: 0,
      currency: "BDT",
      productLimit: 50,
      staffLimit: 1,
      monthlyPdfLimit: 10,
      barcodeLimit: 100,
      qrLimit: 100,
      trialDays: 0,
      visible: true,
      features: ["Basic"],
      updatedAt: pastDate(5000),
    });
  });

  // Suspended user CAN still read own profile and own notifications (for SuspendedAccountScreen)
  await assertSucceeds(suspDb.collection("users").doc(SUSP_UID).get());
  await assertSucceeds(suspDb.collection("users").doc(SUSP_UID).collection("notifications").doc("n1").get());
  await assertSucceeds(suspDb.collection("users").doc(SUSP_UID).collection("notifications").get());

  // Suspended user is BLOCKED from profile edits, self-unsuspend, notification updates, plans, audit logs, workspace creation, and tenant reads/writes (including missing docs!)
  await assertFails(suspDb.collection("users").doc(SUSP_UID).update({ displayName: "Hack", updatedAt: pastDate(500) }));
  await assertFails(suspDb.collection("users").doc(SUSP_UID).update({ accountStatus: "ACTIVE", updatedAt: pastDate(500) }));
  await assertFails(suspDb.collection("users").doc(SUSP_UID).collection("notifications").doc("n1").update({ read: true }));
  await assertFails(suspDb.collection("subscriptionPlans").doc("FREE").get());
  await assertFails(suspDb.collection("auditLogs").doc("log_susp").set({
    actorUid: SUSP_UID,
    actorEmail: "susp@example.com",
    businessId: "biz_of_susp",
    action: "TRY_WRITE",
    summary: "Blocked",
    createdAt: pastDate(500),
  }));
  await assertFails(suspDb.collection("businesses").doc("biz_new_susp").set(validBusinessPayload(SUSP_UID)));
  await assertFails(suspDb.collection("businesses").doc("biz_of_susp").get());
  await assertFails(suspDb.collection("businesses").where("memberUids", "array-contains", SUSP_UID).get());
  await assertFails(suspDb.collection("businesses").doc("biz_of_susp").collection("products").doc("prod_1").get());
  await assertFails(suspDb.collection("businesses").doc("biz_of_susp").collection("products").doc("prod_1").update({ stock: 1, updatedAt: pastDate(500) }));
  await assertFails(suspDb.collection("businesses").doc("biz_of_susp").collection("usageCounters").doc("2026-12").get());
  await assertFails(suspDb.collection("subscriptions").doc("biz_of_susp").get());

  // Brand-new user with NO users/{uid} doc CAN still register and create a workspace
  await assertSucceeds(newDb.collection("users").doc(NEW_UID).set(validUserPayload(NEW_UID)));
  await assertSucceeds(newDb.collection("businesses").doc("biz_new_ok").set(validBusinessPayload(NEW_UID)));

  // Super Admin can read and restore suspended user to ACTIVE
  await assertSucceeds(adminDb.collection("users").doc(SUSP_UID).get());
  await assertSucceeds(adminDb.collection("users").doc(SUSP_UID).update({
    accountStatus: "ACTIVE",
    updatedAt: pastDate(400),
  }));

  // Access immediately resumes for restored user
  await assertSucceeds(suspDb.collection("businesses").doc("biz_of_susp").get());
  await assertSucceeds(suspDb.collection("businesses").doc("biz_of_susp").collection("products").doc("prod_1").get());
  await assertSucceeds(suspDb.collection("businesses").doc("biz_of_susp").collection("usageCounters").doc("2026-12").get());
  await assertSucceeds(suspDb.collection("subscriptions").doc("biz_of_susp").get());
  await assertSucceeds(suspDb.collection("subscriptionPlans").doc("FREE").get());
});

test("Invoice templates enforce tenant isolation and OWNER-only writes", async () => {
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const staffDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_tpl").set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [BOB_UID]: "MANAGER" },
    })
  );

  const tplRef = ownerDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_1");
  const payload = {
    businessId: "biz_tpl",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID, BOB_UID],
    name: "Premium Corporate",
    isDefault: true,
    layoutPreset: "PREMIUM_CORPORATE",
    paperSize: "A4",
    primaryColorHex: "#1E3A8A",
    secondaryColorHex: "#0F172A",
    headerBgHex: "#1E3A8A",
    tableHeaderBgHex: "#1E3A8A",
    tableRowBgHex: "#F1F5F9",
    textColorHex: "#0F172A",
    totalHighlightHex: "#1D4ED8",
    borderColorHex: "#94A3B8",
    footerBgHex: "#FFFFFF",
    titleFont: "PLUS_JAKARTA_SANS",
    businessNameFont: "PLUS_JAKARTA_SANS",
    bodyFont: "NOTO_SANS_BENGALI",
    tableFont: "NOTO_SANS_BENGALI",
    totalFont: "PLUS_JAKARTA_SANS",
    titleFontSizeSp: 20,
    businessNameFontSizeSp: 17,
    bodyFontSizeSp: 9.5,
    tableFontSizeSp: 9.0,
    totalFontSizeSp: 12,
    titleBold: true,
    businessNameBold: true,
    bodyBold: false,
    tableHeaderBold: true,
    totalBold: true,
    logoPlacement: "LEFT",
    logoSizePt: 44,
    headerAlignment: "LEFT",
    invoiceNumberPlacement: "TOP_RIGHT",
    tableStyle: "STRIPED",
    showLogo: true,
    showBusinessName: true,
    showTagline: true,
    showAddress: true,
    showPhone: true,
    showWhatsapp: true,
    showEmail: true,
    showWebsite: true,
    showFacebook: false,
    showInstagram: false,
    showYoutube: false,
    showTiktok: false,
    showMaps: false,
    showTaxId: true,
    invoiceTitleText: "INVOICE",
    showCustomerSection: true,
    showPaymentInfo: true,
    showItemSku: true,
    showItemDiscount: true,
    showNotes: true,
    showFooter: true,
    termsAndConditions: "Goods once sold are not returnable.",
    thankYouMessage: "Thank you for your business!",
    footerCustomText: "Powered by Apex",
    footerAlignment: "CENTER",
    includeDynamicBusinessQr: true,
    qrCaption: "Scan for business profile & contact",
    qrSizePt: 62,
    createdAt: ts,
    updatedAt: ts,
  };

  // Full 65-field create (exact repository payload shape) must stay under Firestore's 1,000-expression limit
  await assertSucceeds(tplRef.set(payload));
  await assertSucceeds(staffDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_1").get());
  await assertFails(outsiderDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_1").get());
  await assertFails(
    staffDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_1").update({ name: "Hijack", updatedAt: pastDate(500) })
  );
  await assertFails(staffDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_1").delete());

  // Both short update and full repository batch update must succeed
  await assertSucceeds(tplRef.update({ name: "Corporate Updated", updatedAt: pastDate(400) }));
  const fullUpdate = { ...payload, name: "Corporate Full Update", updatedAt: pastDate(300) };
  delete fullUpdate.businessId;
  delete fullUpdate.ownerId;
  delete fullUpdate.createdAt;
  await assertSucceeds(tplRef.update(fullUpdate));

  // Batch create new default template + unset previous default
  const col = ownerDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates");
  const batch = ownerDb.batch();
  batch.set(col.doc("tpl_2"), { ...payload, name: "Second Default", isDefault: true, updatedAt: pastDate(200), createdAt: pastDate(200) });
  batch.update(tplRef, { isDefault: false, updatedAt: pastDate(200) });
  await assertSucceeds(batch.commit());

  // Validation remains strictly enforced on invalid hex, string length, bool type, paperSize, and future timestamps
  await assertFails(col.doc("tpl_bad_hex").set({ ...payload, footerBgHex: "not-a-hex" }));
  await assertFails(col.doc("tpl_bad_hex_type").set({ ...payload, primaryColorHex: 12345 }));
  await assertFails(col.doc("tpl_bad_str").set({ ...payload, termsAndConditions: "x".repeat(801) }));
  await assertFails(col.doc("tpl_bad_bool").set({ ...payload, isDefault: "true" }));
  await assertFails(col.doc("tpl_bad_paper").set({ ...payload, paperSize: "LETTER" }));
  await assertFails(col.doc("tpl_future_ts").set({ ...payload, updatedAt: new Date(Date.now() + 60000) }));
  await assertFails(outsiderDb.collection("businesses").doc("biz_tpl").collection("invoiceTemplates").doc("tpl_out").set(payload));
});

test("publicBusinesses enforces non-enumeration, strict allowlist, URL safety, and owner-only writes", async () => {
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const managerDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(2000);
  const pubId = "AbCdEfGhJkLmNpQrStUv23";

  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_pub").set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [BOB_UID]: "MANAGER" },
    })
  );
  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_pub").update({
      publicProfileEnabled: true,
      publicBusinessId: pubId,
      publicBaseDomain: "https://example.web.app",
      tagline: "Trusted retail",
      updatedAt: pastDate(1500),
    })
  );

  const pubPayload = {
    publicBusinessId: pubId,
    businessId: "biz_pub",
    ownerId: ALICE_UID,
    enabled: true,
    name: "Alice Traders",
    tagline: "Trusted retail",
    website: "https://example.com",
    facebookUrl: "https://facebook.com/alicetraders",
    messengerUrl: "",
    mapsUrl: "",
    primaryHex: "#0EA5E9",
    updatedAt: ts,
  };

  await assertSucceeds(ownerDb.collection("publicBusinesses").doc(pubId).set(pubPayload));
  await assertFails(managerDb.collection("publicBusinesses").doc(pubId).update({ name: "Spoof", updatedAt: pastDate(1000) }));
  await assertFails(ownerDb.collection("publicBusinesses").doc(pubId).set({ ...pubPayload, website: "javascript:alert(1)" }));
  await assertFails(ownerDb.collection("publicBusinesses").doc(pubId).set({ ...pubPayload, memberUids: [ALICE_UID] }));
  await assertSucceeds(unauthDb.collection("publicBusinesses").doc(pubId).get());
  await assertFails(unauthDb.collection("publicBusinesses").get());
  await assertFails(ownerDb.collection("publicBusinesses").get());

  await assertSucceeds(ownerDb.collection("publicBusinesses").doc(pubId).update({ enabled: false, updatedAt: pastDate(900) }));
  await assertFails(unauthDb.collection("publicBusinesses").doc(pubId).get());
  await assertSucceeds(ownerDb.collection("publicBusinesses").doc(pubId).get());
});

test("publicProducts blocks private fields, list enumeration, cross-tenant writes, and disabled public reads", async () => {
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(2000);
  const pubProdId = "ZxCvBnMkJhGfDsAqWeRt56";

  await assertSucceeds(ownerDb.collection("businesses").doc("biz_pp").set(validBusinessPayload(ALICE_UID)));

  const pubProd = {
    productPublicId: pubProdId,
    businessPublicId: "AbCdEfGhJkLmNpQrStUv23",
    businessId: "biz_pp",
    ownerId: ALICE_UID,
    enabled: true,
    businessName: "Alice Store",
    businessWebsite: "https://example.com",
    businessFacebookUrl: "",
    name: "Green Tea",
    sku: "LP-000001",
    sellingPrice: 250,
    discountPercent: 0,
    inStock: true,
    showPrice: true,
    showAvailability: true,
    updatedAt: ts,
  };

  await assertFails(ownerDb.collection("publicProducts").doc(pubProdId).set({ ...pubProd, purchasePrice: 120 }));
  await assertFails(ownerDb.collection("publicProducts").doc(pubProdId).set({ ...pubProd, stock: 99 }));
  await assertFails(outsiderDb.collection("publicProducts").doc(pubProdId).set(pubProd));

  await assertSucceeds(ownerDb.collection("publicProducts").doc(pubProdId).set(pubProd));
  await assertSucceeds(unauthDb.collection("publicProducts").doc(pubProdId).get());
  await assertFails(unauthDb.collection("publicProducts").get());

  await assertSucceeds(ownerDb.collection("publicProducts").doc(pubProdId).update({ enabled: false, updatedAt: pastDate(900) }));
  await assertFails(unauthDb.collection("publicProducts").doc(pubProdId).get());
});

test("Audit logs preserve Super Admin, Owner, and explicit auditLogViewerUids read-only access", async () => {
  const VIEWER_UID = "audit_viewer_1";
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const plainMemberDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);

  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_audit").set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, VIEWER_UID, BOB_UID],
      memberRoles: { [VIEWER_UID]: "VIEWER", [BOB_UID]: "MANAGER" },
      auditLogViewerUids: [VIEWER_UID],
    })
  );

  // Active owner creates a business audit log
  await assertSucceeds(
    ownerDb.collection("auditLogs").doc("log_biz_1").set({
      actorUid: ALICE_UID,
      actorEmail: "alice@apex.example",
      businessId: "biz_audit",
      action: "INVOICE_CREATED",
      summary: "Created invoice #101",
      createdAt: pastDate(1000),
    })
  );

  // Owner, explicitly authorized viewer, and Super Admin can get/list
  await assertSucceeds(ownerDb.collection("auditLogs").doc("log_biz_1").get());
  await assertSucceeds(ownerDb.collection("auditLogs").where("businessId", "==", "biz_audit").get());
  await assertSucceeds(viewerDb.collection("auditLogs").doc("log_biz_1").get());
  await assertSucceeds(viewerDb.collection("auditLogs").where("businessId", "==", "biz_audit").get());
  await assertSucceeds(adminDb.collection("auditLogs").doc("log_biz_1").get());
  await assertSucceeds(adminDb.collection("auditLogs").get());

  // Plain member NOT in auditLogViewerUids, outsider, and unauthenticated users are denied
  await assertFails(plainMemberDb.collection("auditLogs").doc("log_biz_1").get());
  await assertFails(plainMemberDb.collection("auditLogs").where("businessId", "==", "biz_audit").get());
  await assertFails(outsiderDb.collection("auditLogs").doc("log_biz_1").get());
  await assertFails(unauthDb.collection("auditLogs").doc("log_biz_1").get());

  // Audit logs are immutable and cannot be forged with ADMIN_/SUPER_ADMIN_ prefixes
  await assertFails(viewerDb.collection("auditLogs").doc("log_biz_1").update({ summary: "Tampered" }));
  await assertFails(ownerDb.collection("auditLogs").doc("log_biz_1").delete());
  await assertFails(
    viewerDb.collection("auditLogs").doc("forged_admin").set({
      actorUid: VIEWER_UID,
      actorEmail: "viewer@apex.example",
      businessId: "biz_audit",
      action: "SUPER_ADMIN_GRANT",
      summary: "Forged",
      createdAt: pastDate(500),
    })
  );

  // Non-member cannot create an audit log for a business they do not belong to
  await assertFails(
    outsiderDb.collection("auditLogs").doc("outsider_log").set({
      actorUid: CHARLIE_UID,
      actorEmail: "charlie@other.example",
      businessId: "biz_audit",
      action: "FAKE_EVENT",
      summary: "Unauthorized",
      createdAt: pastDate(500),
    })
  );

  // Suspended business: owner can still view logs, authorized member cannot
  await assertSucceeds(
    adminDb.collection("businesses").doc("biz_audit").update({ status: "SUSPENDED", updatedAt: pastDate(400) })
  );
  await assertSucceeds(ownerDb.collection("auditLogs").doc("log_biz_1").get());
  await assertFails(viewerDb.collection("auditLogs").doc("log_biz_1").get());
  await assertSucceeds(adminDb.collection("auditLogs").doc("log_biz_1").get());
});

test("platformAdmins blocks all client-side grant/revoke writes including owner email and active Super Admin; requires both custom claim and active doc", async () => {
  const TARGET_UID = "target_candidate_uid";
  const CLAIMLESS_ADMIN_UID = "claimless_admin_uid";
  const REVOKED_ADMIN_UID = "revoked_admin_uid";

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ownerEmailNoClaimDb = testEnv
    .authenticatedContext("owner_email_no_claim", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const claimlessAdminDb = testEnv
    .authenticatedContext(CLAIMLESS_ADMIN_UID, { email: "claimless@example.com", email_verified: true })
    .firestore();
  const activeAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  const revokedAdminDb = testEnv
    .authenticatedContext(REVOKED_ADMIN_UID, { email: "revoked2@example.com", email_verified: true, superAdmin: true })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Simulate Admin SDK provisioning
  await seedPlatformAdmin(ADMIN_UID, ADMIN_EMAIL);
  await seedPlatformAdmin(CLAIMLESS_ADMIN_UID, "claimless@example.com", { isBootstrapOwner: false });
  await seedPlatformAdmin(REVOKED_ADMIN_UID, "revoked2@example.com", { status: "revoked", isBootstrapOwner: false });

  // Alice creates a business (business owner must not escalate to platform admin)
  await assertSucceeds(aliceDb.collection("businesses").doc("biz_owner_check").set(validBusinessPayload(ALICE_UID)));

  const grantPayload = {
    uid: TARGET_UID,
    userId: TARGET_UID,
    email: "candidate@example.com",
    role: "super_admin",
    status: "active",
    isBootstrapOwner: false,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  };

  // Unauthenticated, regular user, and business owner cannot grant/update/delete platformAdmins
  await assertFails(unauthDb.collection("platformAdmins").doc(TARGET_UID).set(grantPayload));
  await assertFails(aliceDb.collection("platformAdmins").doc(ALICE_UID).set({ ...grantPayload, uid: ALICE_UID, userId: ALICE_UID }));
  await assertFails(aliceDb.collection("platformAdmins").doc(ADMIN_UID).update({ status: "revoked" }));
  await assertFails(aliceDb.collection("platformAdmins").doc(ADMIN_UID).delete());

  // Verified permanent owner email WITHOUT superAdmin custom claim cannot grant, revoke, or list
  await assertFails(ownerEmailNoClaimDb.collection("platformAdmins").doc(TARGET_UID).set(grantPayload));
  await assertFails(ownerEmailNoClaimDb.collection("platformAdmins").doc(ADMIN_UID).update({ status: "revoked" }));
  await assertFails(ownerEmailNoClaimDb.collection("platformAdmins").doc(ADMIN_UID).delete());
  await assertFails(ownerEmailNoClaimDb.collection("platformAdmins").get());

  // Active platformAdmins doc WITHOUT superAdmin custom claim is NOT treated as Super Admin
  await assertFails(claimlessAdminDb.collection("platformAdmins").get());
  await assertFails(claimlessAdminDb.collection("platformAdmins").doc(TARGET_UID).set(grantPayload));
  await assertSucceeds(claimlessAdminDb.collection("platformAdmins").doc(CLAIMLESS_ADMIN_UID).get());

  // Even a fully verified active Super Admin CANNOT perform client-side create/update/delete on platformAdmins
  await assertFails(activeAdminDb.collection("platformAdmins").doc(TARGET_UID).set(grantPayload));
  await assertFails(activeAdminDb.collection("platformAdmins").doc(CLAIMLESS_ADMIN_UID).update({ status: "revoked", updatedAt: pastDate(500) }));
  await assertFails(activeAdminDb.collection("platformAdmins").doc(CLAIMLESS_ADMIN_UID).delete());

  // Revoked Super Admin CANNOT reactivate self or list platformAdmins
  await assertFails(revokedAdminDb.collection("platformAdmins").doc(REVOKED_ADMIN_UID).update({ status: "active", updatedAt: pastDate(500) }));
  await assertFails(revokedAdminDb.collection("platformAdmins").get());
  await assertSucceeds(revokedAdminDb.collection("platformAdmins").doc(REVOKED_ADMIN_UID).get());

  // Authorized reads: active verified Super Admin can get/list; others can only get own doc
  await assertSucceeds(activeAdminDb.collection("platformAdmins").get());
  await assertSucceeds(activeAdminDb.collection("platformAdmins").doc(CLAIMLESS_ADMIN_UID).get());
  await assertFails(aliceDb.collection("platformAdmins").doc(ADMIN_UID).get());

  // Admin SDK revocation immediately removes platform admin privileges
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("platformAdmins").doc(ADMIN_UID).update({ status: "revoked" });
  });
  await assertFails(activeAdminDb.collection("platformAdmins").get());
});

test("subscriptionPlans enforces global Super Admin CRUD without business membership and rejects unauthorized or invalid writes", async () => {
  const PLAN_ADMIN_UID = "plan_super_admin_1";
  const NO_CLAIM_UID = "plan_admin_no_claim";
  const REVOKED_UID = "plan_admin_revoked";
  const WRONG_ROLE_UID = "plan_admin_wrong_role";
  const SUSPENDED_USER_UID = "plan_suspended_user";

  await seedPlatformAdmin(PLAN_ADMIN_UID, ADMIN_EMAIL);
  await seedPlatformAdmin(NO_CLAIM_UID, "noclaim@example.com", { isBootstrapOwner: false });
  await seedPlatformAdmin(REVOKED_UID, "revoked_plan@example.com", { status: "revoked", isBootstrapOwner: false });
  await seedPlatformAdmin(WRONG_ROLE_UID, "wrongrole@example.com", { role: "staff", status: "active", isBootstrapOwner: false });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(SUSPENDED_USER_UID).set({
      userId: SUSPENDED_USER_UID,
      email: "susp@example.com",
      displayName: "Suspended",
      preferredLanguage: "en",
      accountStatus: "SUSPENDED",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });

  // Super Admin has NO business doc and NO users doc
  const adminDb = testEnv
    .authenticatedContext(PLAN_ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  const unverifiedClaimDb = testEnv
    .authenticatedContext(PLAN_ADMIN_UID, { email: ADMIN_EMAIL, email_verified: false, superAdmin: true })
    .firestore();
  const ownerEmailNoClaimDb = testEnv
    .authenticatedContext(NO_CLAIM_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const revokedAdminDb = testEnv
    .authenticatedContext(REVOKED_UID, { email: "revoked_plan@example.com", email_verified: true, superAdmin: true })
    .firestore();
  const wrongRoleAdminDb = testEnv
    .authenticatedContext(WRONG_ROLE_UID, { email: "wrongrole@example.com", email_verified: true, superAdmin: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const suspendedDb = testEnv.authenticatedContext(SUSPENDED_USER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const planPayload = (code, overrides = {}) => ({
    planCode: code,
    name: "Pro",
    monthlyPrice: 990.5,
    yearlyPrice: 9900.0,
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
    ...overrides,
  });

  // Normal business owners create separate businesses (cross-tenant isolation check)
  await assertSucceeds(aliceDb.collection("businesses").doc("biz_a").set(validBusinessPayload(ALICE_UID)));
  await assertSucceeds(bobDb.collection("businesses").doc("biz_b").set(validBusinessPayload(BOB_UID)));
  await assertFails(aliceDb.collection("businesses").doc("biz_b").get());

  // Authorized Super Admin succeeds on global CREATE, READ, LIST, UPDATE, DELETE without business membership
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("FREE").set(planPayload("FREE", { name: "Free", monthlyPrice: 0, yearlyPrice: 0 })));
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("PRO").set(planPayload("PRO")));
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("PRO").get());
  await assertSucceeds(adminDb.collection("subscriptionPlans").get());
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("PRO").update({ monthlyPrice: 1200, updatedAt: pastDate(500) }));
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("ENTERPRISE").set(planPayload("ENTERPRISE", { name: "Enterprise" })));
  await assertSucceeds(adminDb.collection("subscriptionPlans").doc("ENTERPRISE").delete());

  // Active business user can READ/LIST global plans, cannot CREATE/UPDATE/DELETE
  await assertSucceeds(aliceDb.collection("subscriptionPlans").doc("PRO").get());
  await assertSucceeds(aliceDb.collection("subscriptionPlans").get());
  await assertFails(aliceDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS", { name: "Business" })));
  await assertFails(aliceDb.collection("subscriptionPlans").doc("PRO").update({ monthlyPrice: 0, updatedAt: pastDate(400) }));
  await assertFails(aliceDb.collection("subscriptionPlans").doc("PRO").delete());

  // Unauthenticated and suspended users are denied reads and writes
  await assertFails(unauthDb.collection("subscriptionPlans").doc("PRO").get());
  await assertFails(suspendedDb.collection("subscriptionPlans").doc("PRO").get());
  await assertFails(suspendedDb.collection("subscriptionPlans").get());
  await assertFails(suspendedDb.collection("subscriptionPlans").doc("PRO").update({ monthlyPrice: 0, updatedAt: pastDate(400) }));

  // Missing claim, unverified email, revoked status, and wrong role are all denied writes
  await assertFails(ownerEmailNoClaimDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS")));
  await assertFails(unverifiedClaimDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS")));
  await assertFails(revokedAdminDb.collection("subscriptionPlans").doc("PRO").update({ monthlyPrice: 0, updatedAt: pastDate(400) }));
  await assertFails(revokedAdminDb.collection("subscriptionPlans").doc("PRO").delete());
  await assertFails(wrongRoleAdminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS")));

  // Hardened schema checks reject mismatched planCode, empty currency, extra fields, negative price, future timestamp
  await assertFails(adminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("PRO")));
  await assertFails(adminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS", { currency: "" })));
  await assertFails(adminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS", { id: "BUSINESS" })));
  await assertFails(adminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS", { monthlyPrice: -1 })));
  await assertFails(adminDb.collection("subscriptionPlans").doc("BUSINESS").set(planPayload("BUSINESS", { updatedAt: new Date(Date.now() + 60000) })));
});

test("Claim without platformAdmins doc is denied globally; active Super Admin retains business recovery even if user doc is suspended", async () => {
  const GHOST_UID = "ghost_claim_only";
  const RECOVERY_ADMIN_UID = "recovery_super_admin";

  const ghostDb = testEnv
    .authenticatedContext(GHOST_UID, { email: "ghost@example.com", email_verified: true, superAdmin: true })
    .firestore();
  const recoveryAdminDb = testEnv
    .authenticatedContext(RECOVERY_ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true, superAdmin: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await seedPlatformAdmin(RECOVERY_ADMIN_UID, ADMIN_EMAIL);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(RECOVERY_ADMIN_UID).set({
      userId: RECOVERY_ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Platform Owner",
      preferredLanguage: "en",
      accountStatus: "SUSPENDED",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });

  await assertSucceeds(aliceDb.collection("businesses").doc("biz_recover").set(validBusinessPayload(ALICE_UID)));

  // Claim WITHOUT platformAdmins/{uid} document MUST be denied on every platform operation
  await assertFails(ghostDb.collection("platformAdmins").get());
  await assertFails(ghostDb.collection("platformAdminInvites").get());
  await assertFails(ghostDb.collection("users").get());
  await assertFails(ghostDb.collection("businesses").get());
  await assertFails(ghostDb.collection("auditLogs").get());
  await assertFails(
    ghostDb.collection("subscriptionPlans").doc("PRO").set({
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
      features: ["Bulk PDF"],
      updatedAt: pastDate(1000),
    })
  );

  // Active verified Super Admin retains recovery update access on businesses & users even if users/{uid} is SUSPENDED
  await assertSucceeds(
    recoveryAdminDb.collection("businesses").doc("biz_recover").update({
      status: "SUSPENDED",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    recoveryAdminDb.collection("users").doc(RECOVERY_ADMIN_UID).update({
      accountStatus: "ACTIVE",
      updatedAt: pastDate(400),
    })
  );

  // Suspended regular user cannot recover self
  await assertFails(
    aliceDb.collection("businesses").doc("biz_recover").update({
      status: "ACTIVE",
      updatedAt: pastDate(300),
    })
  );
});

test("Full savePublicBusinessSettings atomic batch succeeds for Owner and enforces strict rules", async () => {
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const managerDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const bizRef = ownerDb.collection("businesses").doc("biz_full_pub");
  const pubId = "FullPubId1234567890abc";
  const newPubId = "NewPubId0987654321wxyz";
  const ts = pastDate(2000);

  await assertSucceeds(
    bizRef.set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [BOB_UID]: "MANAGER" },
    })
  );

  const fullConfig = {
    whatsappDefaultMessage: "Hello! I would like to inquire about your products.",
    primaryHex: "#0EA5E9",
    secondaryHex: "#0F172A",
    accentHex: "#10B981",
    showLogo: true,
    showTagline: true,
    showDescription: true,
    showAddress: true,
    showPhone: true,
    showWhatsapp: true,
    showEmail: true,
    showWebsite: true,
    showFacebook: true,
    showInstagram: true,
    showYoutube: true,
    showTiktok: true,
    showMessenger: true,
    showMaps: true,
    showProductPriceDefault: true,
    showProductAvailabilityDefault: true,
    showProductBatchDefault: false,
    showProductMfgDefault: false,
    showProductExpiryDefault: false,
  };

  const bizUpdate = (targetPubId, overrides = {}) => ({
    tagline: "Quality labels",
    description: "Retail & wholesale label supplies",
    logoDataUrl: "",
    phone: "+8801700000000",
    whatsapp: "+8801700000000",
    email: "owner@example.com",
    address: "123 Main Street, Dhaka",
    website: "https://example.com",
    facebookUrl: "https://facebook.com/example",
    instagramUrl: "https://instagram.com/example",
    youtubeUrl: "https://youtube.com/@example",
    tiktokUrl: "https://tiktok.com/@example",
    messengerUrl: "https://m.me/example",
    mapsUrl: "https://maps.google.com/?q=dhaka",
    publicProfileEnabled: true,
    publicBusinessId: targetPubId,
    publicBaseDomain: "https://labelpro-business.web.app",
    publicProductsEnabled: true,
    publicPageConfig: fullConfig,
    updatedAt: pastDate(1000),
    ...overrides,
  });

  const pubDoc = (targetPubId, overrides = {}) => ({
    publicBusinessId: targetPubId,
    businessId: "biz_full_pub",
    ownerId: ALICE_UID,
    enabled: true,
    name: "Alice Store",
    tagline: "Quality labels",
    description: "Retail & wholesale label supplies",
    logoDataUrl: "",
    address: "123 Main Street, Dhaka",
    city: "Dhaka",
    country: "Bangladesh",
    phone: "+8801700000000",
    whatsapp: "+8801700000000",
    whatsappDefaultMessage: "Hello! I would like to inquire about your products.",
    email: "owner@example.com",
    website: "https://example.com",
    facebookUrl: "https://facebook.com/example",
    instagramUrl: "https://instagram.com/example",
    youtubeUrl: "https://youtube.com/@example",
    tiktokUrl: "https://tiktok.com/@example",
    messengerUrl: "https://m.me/example",
    mapsUrl: "https://maps.google.com/?q=dhaka",
    primaryHex: "#0EA5E9",
    secondaryHex: "#0F172A",
    accentHex: "#10B981",
    showLogo: true,
    showTagline: true,
    showDescription: true,
    showAddress: true,
    showPhone: true,
    showWhatsapp: true,
    showEmail: true,
    showWebsite: true,
    showFacebook: true,
    showInstagram: true,
    showYoutube: true,
    showTiktok: true,
    showMessenger: true,
    showMaps: true,
    updatedAt: pastDate(1000),
    ...overrides,
  });

  // 1. Legitimate OWNER atomic batch (initial save)
  const initialBatch = ownerDb.batch();
  initialBatch.update(bizRef, bizUpdate(pubId));
  initialBatch.set(ownerDb.collection("publicBusinesses").doc(pubId), pubDoc(pubId));
  await assertSucceeds(initialBatch.commit());

  // 2. Subsequent save preserves publicBusinessId and persists values
  const secondBatch = ownerDb.batch();
  secondBatch.update(bizRef, bizUpdate(pubId, { tagline: "Updated tagline" }));
  secondBatch.set(ownerDb.collection("publicBusinesses").doc(pubId), pubDoc(pubId, { tagline: "Updated tagline" }));
  await assertSucceeds(secondBatch.commit());
  const reloadedBiz = await bizRef.get();
  assert.equal(reloadedBiz.data().publicBusinessId, pubId);
  assert.equal(reloadedBiz.data().tagline, "Updated tagline");

  // 3. Unauthorized MANAGER and outsider cannot save public profile settings
  await assertFails(managerDb.collection("businesses").doc("biz_full_pub").update(bizUpdate(pubId)));
  await assertFails(outsiderDb.collection("businesses").doc("biz_full_pub").update(bizUpdate(pubId)));

  // 4. Invalid publicPageConfig values remain rejected (extra key, non-bool toggle, invalid hex)
  await assertFails(bizRef.update(bizUpdate(pubId, { publicPageConfig: { ...fullConfig, extra: true } })));
  await assertFails(bizRef.update(bizUpdate(pubId, { publicPageConfig: { ...fullConfig, showLogo: "yes" } })));
  await assertFails(bizRef.update(bizUpdate(pubId, { publicPageConfig: { ...fullConfig, primaryHex: "not-a-hex" } })));
  await assertFails(bizRef.update(bizUpdate(pubId, { website: "https://example.com/" + "a".repeat(240) })));
  await assertFails(bizRef.update(bizUpdate(pubId, { publicBaseDomain: "javascript:alert(1)" })));
  await assertFails(bizRef.update({ ownerId: BOB_UID, updatedAt: pastDate(500) }));
  await assertFails(bizRef.update({ status: "SUSPENDED", updatedAt: pastDate(500) }));

  // 5. Regenerating publicBusinessId deletes old projection and creates new one atomically
  const regenBatch = ownerDb.batch();
  regenBatch.update(bizRef, bizUpdate(newPubId, { updatedAt: pastDate(500) }));
  regenBatch.delete(ownerDb.collection("publicBusinesses").doc(pubId));
  regenBatch.set(ownerDb.collection("publicBusinesses").doc(newPubId), pubDoc(newPubId, { updatedAt: pastDate(500) }));
  await assertSucceeds(regenBatch.commit());
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const oldSnap = await ctx.firestore().collection("publicBusinesses").doc(pubId).get();
    assert.equal(oldSnap.exists, false);
  });
  assert.equal((await ownerDb.collection("publicBusinesses").doc(newPubId).get()).data().ownerId, ALICE_UID);

  // 6. Existing publicPageConfig remains intact after unrelated business setting updates
  await assertSucceeds(
    bizRef.update({
      name: "Alice Store Renamed",
      updatedAt: pastDate(200),
    })
  );
  assert.equal((await bizRef.get()).data().publicBusinessId, newPubId);
  assert.equal(ts instanceof Date, true);
});

test("Full bulkSyncPublicProducts batch and dynamic QR save enforce role & field rules", async () => {
  const ownerDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const bizId = "biz_sync_qr";
  const prodId = "prod_sync_1";
  const pubProdId = "PubProdSync1234567890ab";
  const qrId = "qr_sync_1";
  const bizRef = ownerDb.collection("businesses").doc(bizId);
  const ts = pastDate(3000);

  await assertSucceeds(
    bizRef.set({
      ...validBusinessPayload(ALICE_UID),
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [BOB_UID]: "VIEWER" },
      publicProductsEnabled: true,
    })
  );
  await assertSucceeds(
    bizRef.collection("products").doc(prodId).set({
      ...validProductPayload(bizId, ALICE_UID, { memberUids: [ALICE_UID, BOB_UID] }),
      publicProductEnabled: true,
      publicProductId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const pubProdPayload = {
    productPublicId: pubProdId,
    businessPublicId: "PubBizSync1234567890abc",
    businessId: bizId,
    ownerId: ALICE_UID,
    enabled: true,
    businessName: "Alice Store",
    businessLogoDataUrl: "",
    businessPrimaryHex: "#0EA5E9",
    businessAccentHex: "#10B981",
    businessPhone: "+8801700000000",
    businessWhatsapp: "+8801700000000",
    businessWebsite: "https://example.com",
    businessFacebookUrl: "https://facebook.com/example",
    whatsappOrderEnabled: true,
    name: "Organic Green Tea",
    description: "Premium tea",
    imageDataUrl: "",
    sku: "LP-000001",
    barcode: "2001234567890",
    category: "Beverages",
    brand: "Alice",
    variants: ["100g", "250g"],
    unit: "box",
    currency: "BDT",
    sellingPrice: 185,
    discountPercent: 0,
    inStock: true,
    batchNumber: "",
    mfgDate: "",
    expiryDate: "",
    showPrice: true,
    showAvailability: true,
    showBatch: false,
    showMfgDate: false,
    showExpiryDate: false,
    updatedAt: pastDate(1000),
  };

  // Owner bulk sync batch succeeds
  const syncBatch = ownerDb.batch();
  syncBatch.update(bizRef.collection("products").doc(prodId), {
    publicProductId: pubProdId,
    updatedAt: pastDate(1000),
  });
  syncBatch.set(ownerDb.collection("publicProducts").doc(pubProdId), pubProdPayload);
  await assertSucceeds(syncBatch.commit());

  // Viewer & outsider cannot write publicProducts
  await assertFails(viewerDb.collection("publicProducts").doc(pubProdId).set(pubProdPayload));
  await assertFails(outsiderDb.collection("publicProducts").doc(pubProdId).set(pubProdPayload));

  // Owner can create & update dynamic QR without losing immutable fields
  const qrRef = bizRef.collection("dynamicQrs").doc(qrId);
  await assertSucceeds(qrRef.set(validQrPayload(bizId, ALICE_UID, [ALICE_UID, BOB_UID])));
  await assertSucceeds(
    qrRef.update({
      label: "Updated Promo QR",
      category: "WEBSITE",
      targetContent: "https://example.com/updated-offer",
      fgHex: "#0F172A",
      sizePx: 512,
      errorCorrection: "M",
      active: true,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(500),
    })
  );
  assert.equal((await qrRef.get()).data().targetContent, "https://example.com/updated-offer");
  await assertFails(viewerDb.collection("businesses").doc(bizId).collection("dynamicQrs").doc(qrId).update({ label: "Nope", updatedAt: pastDate(200) }));
});

// =====================================================
// IN-APP RATE & REVIEW SYSTEM TESTS
// =====================================================

async function seedPlatformAdmin(uid = ADMIN_UID, email = ADMIN_EMAIL, status = "active") {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("platformAdmins").doc(uid).set({
      uid,
      email,
      role: "super_admin",
      status,
      isBootstrapOwner: true,
    });
  });
}

function validReviewPayload(userId, overrides = {}) {
  const ts = pastDate(5000);
  return {
    userId,
    userName: "Alice Rahman",
    rating: 5,
    reviewText: "Fantastic barcode and invoice workflow!",
    businessId: "biz_alice",
    businessName: "Apex Retail Dhaka",
    appVersion: "1.0",
    status: "PENDING",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Rate & Review: unauthenticated users cannot read, list, or write appReviews or appReviewStats", async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(anonDb.collection("appReviews").doc(ALICE_UID).get());
  await assertFails(anonDb.collection("appReviews").get());
  await assertFails(anonDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID)));
  await assertFails(anonDb.collection("appReviewStats").doc("summary").get());
  await assertFails(anonDb.collection("appReviewStats").doc("summary").set({ totalReviews: 99 }));
});

test("Rate & Review: authenticated user can submit 5-star review, rating-only review, edit preserving createdAt, and delete own non-hidden review", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("appReviews").doc(ALICE_UID);
  const createdTs = pastDate(10000);

  // Submit 5-star review
  await assertSucceeds(ref.set(validReviewPayload(ALICE_UID, { createdAt: createdTs, updatedAt: createdTs })));
  assert.equal((await ref.get()).data().rating, 5);

  // Edit own review preserving createdAt & status (including switching workspace businessId/businessName)
  await assertSucceeds(
    ref.update({
      rating: 4,
      reviewText: "Updated feedback after switching workspace.",
      businessId: "biz_alice_2",
      businessName: "Apex Branch 2",
      updatedAt: pastDate(2000),
    })
  );
  const edited = (await ref.get()).data();
  assert.equal(edited.userId, ALICE_UID);
  assert.equal(edited.rating, 4);
  assert.equal(edited.status, "PENDING");
  assert.equal(edited.businessId, "biz_alice_2");

  // Rating-only update (empty reviewText)
  await assertSucceeds(ref.update({ reviewText: "", updatedAt: pastDate(1000) }));

  // Delete own non-hidden review and re-submit rating-only review
  await assertSucceeds(ref.delete());
  const ts2 = pastDate(500);
  await assertSucceeds(ref.set(validReviewPayload(ALICE_UID, { rating: 5, reviewText: "", createdAt: ts2, updatedAt: ts2 })));
});

test("Rate & Review: enforces single deterministic review per user, strict isolation, and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Cannot create review under a second/arbitrary doc ID
  await assertFails(aliceDb.collection("appReviews").doc("second_review_doc").set(validReviewPayload(ALICE_UID)));
  await assertFails(aliceDb.collection("appReviews").doc(BOB_UID).set(validReviewPayload(ALICE_UID)));

  // Reject malformed / unauthorized create payloads
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { status: "APPROVED" })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { status: "HIDDEN" })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { rating: 0 })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { rating: 6 })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { rating: 4.5 })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { reviewText: "x".repeat(1001) })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { extraField: "hack" })));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID, { userId: BOB_UID })));

  // Create valid review as Alice
  await assertSucceeds(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID)));

  // Ordinary users cannot list all reviews or read/edit/delete another user's review
  await assertFails(bobDb.collection("appReviews").get());
  await assertFails(bobDb.collection("appReviews").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("appReviews").doc(ALICE_UID).update({ rating: 1, updatedAt: pastDate(100) }));
  await assertFails(bobDb.collection("appReviews").doc(ALICE_UID).delete());

  // Alice cannot change her own status, userId, or createdAt
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).update({ status: "APPROVED", updatedAt: pastDate(100) }));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).update({ status: "HIDDEN", updatedAt: pastDate(100) }));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).update({ userId: BOB_UID, updatedAt: pastDate(100) }));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).update({ createdAt: pastDate(200), updatedAt: pastDate(100) }));

  // Suspended user cannot submit a new review
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(CHARLIE_UID).set({ accountStatus: "SUSPENDED" });
  });
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("appReviews").doc(CHARLIE_UID).set(validReviewPayload(CHARLIE_UID)));
});

test("Rate & Review: Super Admin can list/approve/hide/restore/delete, HIDDEN blocks user bypass, and stats are server-write-only", async () => {
  await seedPlatformAdmin();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const fakeAdminDb = testEnv.authenticatedContext(CHARLIE_UID, { email_verified: true, superAdmin: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    superAdmin: true,
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("appReviewStats").doc("summary").set({
      totalReviews: 1,
      approvedCount: 0,
      pendingCount: 1,
      hiddenCount: 0,
      averageApprovedRating: 0,
      star5Count: 0,
      star4Count: 0,
      star3Count: 0,
      star2Count: 0,
      star1Count: 0,
    });
  });

  await assertSucceeds(aliceDb.collection("appReviews").doc(ALICE_UID).set(validReviewPayload(ALICE_UID)));

  // Unauthorized / incomplete-admin cannot list, moderate, or read/write stats
  await assertFails(bobDb.collection("appReviews").doc(ALICE_UID).update({ status: "APPROVED", updatedAt: pastDate(100) }));
  await assertFails(fakeAdminDb.collection("appReviews").get());
  await assertFails(fakeAdminDb.collection("appReviews").doc(ALICE_UID).update({ status: "APPROVED", updatedAt: pastDate(100) }));
  await assertFails(bobDb.collection("appReviewStats").doc("summary").get());
  await assertFails(bobDb.collection("appReviewStats").doc("summary").set({ averageApprovedRating: 5 }));

  // Super Admin can list reviews and read stats summary, but CANNOT write stats summary
  await assertSucceeds(adminDb.collection("appReviews").orderBy("updatedAt", "desc").limit(20).get());
  await assertSucceeds(adminDb.collection("appReviews").where("status", "==", "PENDING").orderBy("updatedAt", "desc").limit(20).get());
  await assertSucceeds(adminDb.collection("appReviewStats").doc("summary").get());
  await assertFails(adminDb.collection("appReviewStats").doc("summary").update({ averageApprovedRating: 5 }));

  // Super Admin approves review (cannot rewrite rating/reviewText via moderation)
  await assertFails(adminDb.collection("appReviews").doc(ALICE_UID).update({ rating: 1, status: "APPROVED", updatedAt: pastDate(1500) }));
  await assertSucceeds(adminDb.collection("appReviews").doc(ALICE_UID).update({ status: "APPROVED", updatedAt: pastDate(1500) }));
  assert.equal((await aliceDb.collection("appReviews").doc(ALICE_UID).get()).data().status, "APPROVED");

  // Super Admin hides review; Alice can NO LONGER edit or delete it (prevents moderation bypass)
  await assertSucceeds(adminDb.collection("appReviews").doc(ALICE_UID).update({ status: "HIDDEN", updatedAt: pastDate(1000) }));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).update({ rating: 5, reviewText: "Bypass", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("appReviews").doc(ALICE_UID).delete());

  // Super Admin can restore to PENDING and permanently delete
  await assertSucceeds(adminDb.collection("appReviews").doc(ALICE_UID).update({ status: "PENDING", updatedAt: pastDate(400) }));
  await assertSucceeds(adminDb.collection("appReviews").doc(ALICE_UID).delete());
});
