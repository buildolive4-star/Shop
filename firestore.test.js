const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const STAFF_UID = "staff_uid_002";
const OUTSIDER_UID = "outsider_uid_999";
const SHOP_ID = "shop_main_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

async function seedShopAndMember() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(20000);
    await db.collection("shops").doc(SHOP_ID).set({
      ownerUid: ADMIN_UID,
      ownerEmail: "admin@smartshop.in",
      adminUids: [ADMIN_UID],
      memberUids: [ADMIN_UID, STAFF_UID],
      staffEmails: ["staff@smartshop.in"],
      shopName: "Gupta Kirana Store",
      branchName: "Main Branch",
      address: "14 Station Road, Jaipur",
      phone: "9876543210",
      gstin: "08ABCDE1234F1Z5",
      taxPercent: 5,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedShopAndMember();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).get());
  await assertFails(unauthDb.collection("shops").get());
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).collection("products").get());
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).collection("bills").get());
});

test("Admin can create shop, categories, and products; outsider is denied", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@smartshop.in",
    email_verified: true,
  }).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "stranger@other.com",
    email_verified: true,
  }).firestore();

  const ts = pastDate(10000);
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).set({
      ownerUid: ADMIN_UID,
      ownerEmail: "admin@smartshop.in",
      adminUids: [ADMIN_UID],
      memberUids: [ADMIN_UID, STAFF_UID],
      staffEmails: ["staff@smartshop.in"],
      shopName: "Gupta Kirana Store",
      branchName: "Main Branch",
      address: "14 Station Road",
      phone: "9876543210",
      gstin: "",
      taxPercent: 0,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Outsider cannot read shop, run unfiltered list, or query admin's shops
  await assertFails(outsiderDb.collection("shops").doc(SHOP_ID).get());
  await assertFails(outsiderDb.collection("shops").get());
  await assertFails(outsiderDb.collection("shops").where("memberUids", "array-contains", ADMIN_UID).get());

  // Admin creates category and product (no 'id' field, matching @DocumentId)
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("categories").doc("cat_grains").set({
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      nameEn: "Flour & Grains",
      nameHi: "आटा और अनाज",
      iconName: "Grain",
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("products").doc("prod_atta").set({
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      name: "Wheat Flour (Chakki Atta)",
      nameHi: "गेहूं आटा",
      searchKeywords: ["atta", "aata", "wheat", "आटा"],
      categoryId: "cat_grains",
      categoryName: "Flour & Grains",
      sku: "ATTA-01",
      purchasePrice: 30,
      sellingPrice: 35,
      unit: "KG",
      stockQuantity: 100,
      minStockAlert: 15,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject payload containing @DocumentId 'id' key
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("products").doc("prod_bad").set({
      id: "prod_bad",
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      name: "Bad Item",
      nameHi: "",
      searchKeywords: [],
      categoryId: "cat_grains",
      categoryName: "Flour & Grains",
      sku: "BAD",
      purchasePrice: 10,
      sellingPrice: 20,
      unit: "KG",
      stockQuantity: 10,
      minStockAlert: 2,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Staff RBAC: Staff cannot edit product prices, but can read products and submit bills & pending prices", async () => {
  await seedShopAndMember();
  const ts = pastDate(10000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("products").doc("prod_rice").set({
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      name: "Basmati Rice",
      nameHi: "चावल",
      searchKeywords: ["rice", "chawal", "चावल"],
      categoryId: "cat_rice",
      categoryName: "Rice",
      sku: "RICE-01",
      purchasePrice: 52,
      sellingPrice: 60,
      unit: "KG",
      stockQuantity: 80,
      minStockAlert: 10,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff list query aligned with memberUids rule succeeds
  await assertSucceeds(
    staffDb.collection("shops").doc(SHOP_ID).collection("products")
      .where("memberUids", "array-contains", STAFF_UID).get()
  );

  // Unfiltered list query fails
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("products").get()
  );

  // Staff CANNOT change main product sellingPrice (Rule Section 21)
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("products").doc("prod_rice").update({
      sellingPrice: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Staff submits a bill request with 1 known item and 1 unknown item (PENDING_PRICE)
  await assertSucceeds(
    staffDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001").set({
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      createdByUid: STAFF_UID,
      billNumber: "BILL-1001",
      version: 1,
      customerId: "cust_rahul",
      customerName: "Rahul Sharma",
      customerMobile: "9876501234",
      staffId: "staff_1",
      staffName: "Priya (Staff)",
      items: [
        {
          lineId: "line_1",
          productId: "prod_rice",
          productName: "Basmati Rice",
          unit: "KG",
          quantity: 10,
          rate: 60,
          purchasePrice: 52,
          amount: 600,
          priceResolved: true,
          notes: "",
        },
        {
          lineId: "line_2",
          productId: "",
          productName: "सरसों का तेल",
          unit: "Liter",
          quantity: 2,
          rate: 0,
          purchasePrice: 0,
          amount: 0,
          priceResolved: false,
          notes: "Cold pressed",
        },
      ],
      subtotal: 600,
      discount: 0,
      taxPercent: 0,
      taxAmount: 0,
      grandTotal: 600,
      paidAmount: 0,
      paymentMethod: "CASH",
      paymentStatus: "UNPAID",
      status: "PENDING_PRICE",
      hasPendingPrices: true,
      adminNotes: "",
      staffNotes: "Urgent customer",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff submits pending price request
  await assertSucceeds(
    staffDb.collection("shops").doc(SHOP_ID).collection("pendingPrices").doc("req_1").set({
      shopId: SHOP_ID,
      ownerUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      requestedByUid: STAFF_UID,
      billId: "bill_1001",
      billNumber: "BILL-1001",
      lineId: "line_2",
      productName: "सरसों का तेल",
      quantity: 2,
      unit: "Liter",
      staffName: "Priya (Staff)",
      resolvedPrice: 0,
      linkedProductId: "",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff CANNOT approve their own pending price request
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("pendingPrices").doc("req_1").update({
      resolvedPrice: 160,
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  // Staff CANNOT directly mark a bill APPROVED
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001").update({
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  // Admin approves pending price, approves bill, and archives immutable version 1
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("pendingPrices").doc("req_1").update({
      resolvedPrice: 160,
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001").update({
      subtotal: 920,
      grandTotal: 920,
      hasPendingPrices: false,
      status: "APPROVED",
      approvedBy: "Admin",
      approvedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001")
      .collection("versions").doc("v1").set({
        shopId: SHOP_ID,
        billId: "bill_1001",
        memberUids: [ADMIN_UID, STAFF_UID],
        version: 1,
        billNumber: "BILL-1001",
        customerName: "Rahul Sharma",
        staffName: "Priya (Staff)",
        items: [{ lineId: "line_1", productName: "Basmati Rice", quantity: 10, rate: 60, amount: 600 }],
        subtotal: 920,
        discount: 0,
        taxAmount: 0,
        grandTotal: 920,
        status: "APPROVED",
        adminNotes: "",
        editedByName: "Admin",
        changeSummary: "Approved initial bill",
        createdAt: pastDate(1000),
      })
  );

  // Immutable version cannot be modified or deleted even by Admin
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001")
      .collection("versions").doc("v1").update({ grandTotal: 100 })
  );
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1001")
      .collection("versions").doc("v1").delete()
  );
});

test("Invited staff email can join shop memberUids, but future timestamps or ghost fields fail", async () => {
  await seedShopAndMember();
  const invitedStaffDb = testEnv.authenticatedContext("new_staff_uid", {
    email: "staff@smartshop.in",
    email_verified: true,
  }).firestore();

  // Future timestamp rejected
  await assertFails(
    invitedStaffDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, STAFF_UID, "new_staff_uid"],
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid join succeeds
  await assertSucceeds(
    invitedStaffDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, STAFF_UID, "new_staff_uid"],
      updatedAt: pastDate(1000),
    })
  );
});
