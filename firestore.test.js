const { test, describe, before, after } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const serverTimestamp = () => new Date(Date.now() - 1000);
const Timestamp = { fromDate: (d) => d };

const PROJECT_ID = "demo-no-project";
const DATABASE_ID = "ai-studio-android-smartsho-28d4e2dc-44eb-43bb-bc6a-d8c76c51480a";

let testEnv;

const ADMIN1_UID = "admin_buildolive";
const ADMIN2_UID = "admin_daroo";
const STAFF_UID = "staff_family_1";
const OUTSIDER_UID = "random_outsider_1";
const SHOP_ID = "shop_main_001";

function buildShopPayload(ownerUid, ownerEmail, members = [ownerUid], staffEmails = []) {
  return {
    ownerUid,
    ownerEmail,
    adminUids: [ownerUid],
    memberUids: members,
    staffEmails,
    shopName: "Shree Ganesh Kirana",
    branchName: "Main Branch",
    address: "MG Road",
    phone: "9876543210",
    gstin: "",
    taxPercent: 5,
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
}

function buildProductPayload(ownerUid, members = [ownerUid]) {
  return {
    shopId: SHOP_ID,
    ownerUid,
    memberUids: members,
    name: "Gehu Atta",
    nameHi: "गेहूं आटा",
    searchKeywords: ["atta", "आटा"],
    categoryId: "cat_1",
    categoryName: "Flour",
    sku: "GRN-001",
    purchasePrice: 30,
    sellingPrice: 35,
    unit: "KG",
    stockQuantity: 100,
    minStockAlert: 10,
    status: "ACTIVE",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
}

function buildBillPayload(createdByUid, members, status = "PENDING_APPROVAL") {
  return {
    shopId: SHOP_ID,
    ownerUid: ADMIN1_UID,
    memberUids: members,
    createdByUid,
    billNumber: "BILL-1001",
    version: 1,
    customerId: "cust_1",
    customerName: "Ramesh Kumar",
    customerMobile: "9988776655",
    staffId: "st_1",
    staffName: "Raju Staff",
    items: [
      {
        lineId: "l1",
        productId: "prod_1",
        productName: "Gehu Atta",
        unit: "KG",
        quantity: 5,
        rate: 35,
        purchasePrice: 30,
        amount: 175,
        priceResolved: true,
        notes: "",
      },
    ],
    subtotal: 175,
    discount: 0,
    taxPercent: 0,
    taxAmount: 0,
    grandTotal: 175,
    paidAmount: 0,
    paymentMethod: "CASH",
    paymentStatus: "UNPAID",
    status,
    hasPendingPrices: status === "PENDING_PRICE",
    adminNotes: "",
    staffNotes: "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
}

describe("Smart Shop 2-Admin Zero-Trust Firestore Security Rules", () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: "127.0.0.1",
        port: 8085,
        rules: fs.readFileSync("firestore.rules", "utf8"),
      },
    });
    await testEnv.clearFirestore();
  });

  after(async () => {
    if (testEnv) await testEnv.cleanup();
  });

  test("1. Unauthenticated and non-authorized emails cannot create shops or act as admin", async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
    await assertFails(anonDb.collection("shops").doc(SHOP_ID).get());

    const outsiderDb = testEnv
      .authenticatedContext(OUTSIDER_UID, { email: "random@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);
    await assertFails(
      outsiderDb.collection("shops").doc("shop_rogue").set(buildShopPayload(OUTSIDER_UID, "random@gmail.com"))
    );
  });

  test("2. Both authorized admins (buildolive4 & daroo9009) share full Admin access", async () => {
    const admin1Db = testEnv
      .authenticatedContext(ADMIN1_UID, { email: "Buildolive4@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);
    const admin2Db = testEnv
      .authenticatedContext(ADMIN2_UID, { email: "daroo9009@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);

    // Admin 1 creates shop with invited staff email
    await assertSucceeds(
      admin1Db
        .collection("shops")
        .doc(SHOP_ID)
        .set(buildShopPayload(ADMIN1_UID, "buildolive4@gmail.com", [ADMIN1_UID], ["staff@gmail.com"]))
    );

    // Admin 1 creates product
    await assertSucceeds(
      admin1Db.collection("shops").doc(SHOP_ID).collection("products").doc("prod_1").set(buildProductPayload(ADMIN1_UID))
    );

    // Admin 2 immediately lists shops & products and can update product prices!
    const shopsSnap = await assertSucceeds(admin2Db.collection("shops").get());
    assert.strictEqual(shopsSnap.size >= 1, true);
    const prodsSnap = await assertSucceeds(admin2Db.collection("shops").doc(SHOP_ID).collection("products").get());
    assert.strictEqual(prodsSnap.size >= 1, true);
    await assertSucceeds(
      admin2Db.collection("shops").doc(SHOP_ID).collection("products").doc("prod_1").update({
        sellingPrice: 38,
        updatedAt: serverTimestamp(),
      })
    );

    // Reject @DocumentId field inside payload
    await assertFails(
      admin1Db.collection("shops").doc(SHOP_ID).collection("products").doc("prod_bad").set({
        id: "prod_bad",
        ...buildProductPayload(ADMIN1_UID),
      })
    );
  });

  test("3. Invited staff can read products & submit bills, but CANNOT edit prices or approve bills", async () => {
    const staffDb = testEnv
      .authenticatedContext(STAFF_UID, { email: "staff@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);
    const admin2Db = testEnv
      .authenticatedContext(ADMIN2_UID, { email: "daroo9009@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);

    // Staff joins shop via staffEmails
    await assertSucceeds(
      staffDb.collection("shops").doc(SHOP_ID).update({
        memberUids: [ADMIN1_UID, STAFF_UID],
        updatedAt: serverTimestamp(),
      })
    );

    // Staff immediately sees all products in the shop!
    const prodsSnap = await assertSucceeds(staffDb.collection("shops").doc(SHOP_ID).collection("products").get());
    assert.strictEqual(prodsSnap.size >= 1, true);

    // Staff CANNOT edit product prices
    await assertFails(
      staffDb.collection("shops").doc(SHOP_ID).collection("products").doc("prod_1").update({
        sellingPrice: 1,
        updatedAt: serverTimestamp(),
      })
    );

    // Staff submits a pending bill
    await assertSucceeds(
      staffDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1").set(
        buildBillPayload(STAFF_UID, [ADMIN1_UID, STAFF_UID], "PENDING_APPROVAL")
      )
    );

    // Staff CANNOT self-approve bill
    await assertFails(
      staffDb.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1").update({
        status: "APPROVED",
        updatedAt: serverTimestamp(),
      })
    );

    // Admin 2 approves bill & creates immutable version snapshot
    await assertSucceeds(
      admin2Db.collection("shops").doc(SHOP_ID).collection("bills").doc("bill_1").update({
        status: "APPROVED",
        approvedBy: "Daroo Admin",
        approvedAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );

    await assertSucceeds(
      admin2Db
        .collection("shops")
        .doc(SHOP_ID)
        .collection("bills")
        .doc("bill_1")
        .collection("versions")
        .doc("v1_12345")
        .set({
          shopId: SHOP_ID,
          billId: "bill_1",
          memberUids: [ADMIN1_UID, STAFF_UID],
          version: 1,
          billNumber: "BILL-1001",
          customerName: "Ramesh Kumar",
          staffName: "Raju Staff",
          items: buildBillPayload(STAFF_UID, [ADMIN1_UID, STAFF_UID]).items,
          subtotal: 175,
          discount: 0,
          taxAmount: 0,
          grandTotal: 175,
          status: "APPROVED",
          adminNotes: "",
          editedByName: "Daroo Admin",
          changeSummary: "Approved v1",
          createdAt: serverTimestamp(),
        })
    );

    // Versions are strictly immutable even for Admins
    await assertFails(
      admin2Db
        .collection("shops")
        .doc(SHOP_ID)
        .collection("bills")
        .doc("bill_1")
        .collection("versions")
        .doc("v1_12345")
        .delete()
    );
  });

  test("4. Uninvited outsider cannot read shop or subcollections; future timestamps rejected", async () => {
    const outsiderDb = testEnv
      .authenticatedContext(OUTSIDER_UID, { email: "stranger@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);
    const admin1Db = testEnv
      .authenticatedContext(ADMIN1_UID, { email: "buildolive4@gmail.com", email_verified: true })
      .firestore(DATABASE_ID);

    await assertFails(outsiderDb.collection("shops").doc(SHOP_ID).get());
    await assertFails(outsiderDb.collection("shops").doc(SHOP_ID).collection("products").get());
    await assertFails(outsiderDb.collection("shops").doc(SHOP_ID).collection("bills").get());

    const futureDate = new Date(Date.now() + 86400000);
    await assertFails(
      admin1Db.collection("shops").doc(SHOP_ID).collection("products").doc("prod_future").set({
        ...buildProductPayload(ADMIN1_UID),
        createdAt: Timestamp.fromDate(futureDate),
      })
    );
  });
});
