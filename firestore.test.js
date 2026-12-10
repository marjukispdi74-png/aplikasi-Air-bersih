const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "marjuki_admin_123";
const BOB_UID = "other_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user: cannot read or write config, customers, or bills", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/customers`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/bills`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/config/business`).set({
      businessName: "Biro Marjuki",
      address: "RT 11",
      defaultTariff: 50000,
      targetCustomers: 150,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid BusinessConfig create and update succeed; shadow fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/config/business`).set({
      businessName: "Biro Marjuki",
      address: "RT 11",
      defaultTariff: 50000,
      targetCustomers: 150,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/config/business`).update({
      defaultTariff: 55000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/config/business`).update({
      ghostField: "hack",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid Customer CRUD succeeds; @DocumentId 'id' and cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/customers/cust_001`).set({
      customerNumber: "001",
      name: "Bpk. Slamet",
      address: "RT 11",
      phone: "08123456789",
      monthlyTariff: 50000,
      activeStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/customers/cust_001`).update({
      name: "Bpk. Slamet Widodo",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra @DocumentId 'id' key
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/customers/cust_002`).set({
      id: "cust_002",
      customerNumber: "002",
      name: "Ibu Sari",
      address: "RT 11",
      phone: "",
      monthlyTariff: 50000,
      activeStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection(`users/${ALICE_UID}/customers`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/customers/cust_001`).update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("WaterBill lifecycle: UNPAID -> PAID succeeds; PAID terminal lock prevents tampering; future timestamp fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create UNPAID bill without paidAt
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_001_2026-12`).set({
      customerId: "cust_001",
      customerNumber: "001",
      customerName: "Bpk. Slamet",
      customerAddress: "RT 11",
      period: "2026-12",
      periodLabel: "Desember 2026",
      amount: 50000,
      paymentStatus: "UNPAID",
      receiptNumber: "",
      paymentMethod: "",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_002_2026-12`).set({
      customerId: "cust_002",
      customerNumber: "002",
      customerName: "Ibu Sari",
      customerAddress: "RT 11",
      period: "2026-12",
      periodLabel: "Desember 2026",
      amount: 50000,
      paymentStatus: "UNPAID",
      receiptNumber: "",
      paymentMethod: "",
      notes: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Transition UNPAID -> PAID
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_001_2026-12`).update({
      paymentStatus: "PAID",
      receiptNumber: "BM-202612-001",
      paymentMethod: "TUNAI",
      notes: "Lunas tunai",
      paidAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: once PAID, cannot tamper with amount or revert to UNPAID
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_001_2026-12`).update({
      amount: 10000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_001_2026-12`).update({
      paymentStatus: "UNPAID",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Direct PAID creation (instant transaction) also succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bills/cust_003_2026-12`).set({
      customerId: "cust_003",
      customerNumber: "003",
      customerName: "Bpk. Budi",
      customerAddress: "RT 11",
      period: "2026-12",
      periodLabel: "Desember 2026",
      amount: 50000,
      paymentStatus: "PAID",
      receiptNumber: "BM-202612-003",
      paymentMethod: "TRANSFER",
      notes: "",
      paidAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List queries succeed for owner
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/bills`).get());
});
