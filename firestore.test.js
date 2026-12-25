const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

function validProfilePayload(uid, created) {
  return {
    userId: uid,
    businessName: "Moyo Timber & Roofing",
    ownerName: "T. Moyo",
    phone: "+263 77 123 4567",
    email: "t.moyo@example.com",
    address: "Harare, Zimbabwe",
    currency: "USD",
    defaultValidityDays: 14,
    defaultTerms: "50% deposit required.",
    nextQuoteSeq: 1,
    profileCompleted: true,
    createdAt: created,
    updatedAt: created,
  };
}

function validQuotationPayload(uid, created) {
  return {
    userId: uid,
    quoteNumber: "Q-001",
    issueDateMillis: Date.now() - 86400000,
    validUntilMillis: Date.now() + 86400000 * 14,
    customerName: "Chikomo Builders",
    customerPhone: "+263 71 222 3333",
    customerAddress: "Ruwa Stand 42",
    status: "DRAFT",
    discountAmount: 10.0,
    transportCost: 35.0,
    notesAndTerms: "Prices in USD.",
    items: [
      {
        description: "IBR sheets (3.6m, 0.4mm)",
        category: "Roofing Material",
        quantity: 20,
        unit: "sheet",
        unitPrice: 22.0,
        sortOrder: 0,
      },
    ],
    localUpdatedAtMillis: Date.now() - 1000,
    createdAt: created,
    updatedAt: created,
  };
}

function validPricePayload(uid, created) {
  return {
    userId: uid,
    name: "Pit sand",
    category: "Building",
    unit: "load",
    defaultPrice: 65.0,
    preloaded: true,
    localUpdatedAtMillis: Date.now() - 1000,
    createdAt: created,
    updatedAt: created,
  };
}

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 5000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("business").doc("profile").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("quotations").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("quotations").doc("q_1").set(validQuotationPayload(ALICE_UID, created))
  );
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("priceList").get());
});

test("Owner can create, read, update, and list business profile", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const ref = alice.collection("users").doc(ALICE_UID).collection("business").doc("profile");

  await assertSucceeds(ref.set(validProfilePayload(ALICE_UID, created)));
  await assertSucceeds(ref.get());
  await assertSucceeds(
    ref.update({
      businessName: "Moyo Carpentry & Building",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    ref.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, update, and delete quotations & priceList", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const qRef = alice.collection("users").doc(ALICE_UID).collection("quotations").doc("q_uuid_001");
  await assertSucceeds(qRef.set(validQuotationPayload(ALICE_UID, created)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("quotations").get());
  await assertSucceeds(
    qRef.update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(qRef.delete());

  const pRef = alice.collection("users").doc(ALICE_UID).collection("priceList").doc("p_uuid_001");
  await assertSucceeds(pRef.set(validPricePayload(ALICE_UID, created)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("priceList").get());
  await assertSucceeds(
    pRef.update({
      defaultPrice: 70.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(pRef.delete());
});

test("Cross-user isolation blocks Bob from accessing Alice's business, quotations, and prices", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("business").doc("profile").set(validProfilePayload(ALICE_UID, created));
    await db.collection("users").doc(ALICE_UID).collection("quotations").doc("q_alice").set(validQuotationPayload(ALICE_UID, created));
    await db.collection("users").doc(ALICE_UID).collection("priceList").doc("p_alice").set(validPricePayload(ALICE_UID, created));
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("business").doc("profile").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("quotations").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("quotations").doc("q_alice").update({ status: "REJECTED" }));
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("priceList").doc("p_alice").delete());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("quotations").doc("q_spoof").set(validQuotationPayload(BOB_UID, created)));
});

test("Rejects invalid status enum, tampered future timestamps, and extra id field", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const badStatus = { ...validQuotationPayload(ALICE_UID, created), status: "PAID_OFF" };
  await assertFails(alice.collection("users").doc(ALICE_UID).collection("quotations").doc("q_bad1").set(badStatus));

  const futureTs = validQuotationPayload(ALICE_UID, new Date(Date.now() + 60000));
  await assertFails(alice.collection("users").doc(ALICE_UID).collection("quotations").doc("q_bad2").set(futureTs));

  const withIdField = { ...validQuotationPayload(ALICE_UID, created), id: "q_bad3" };
  await assertFails(alice.collection("users").doc(ALICE_UID).collection("quotations").doc("q_bad3").set(withIdField));
});
