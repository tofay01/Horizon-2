const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_seller_1";
const BOB_UID = "bob_buyer_2";
const CHARLIE_UID = "charlie_intruder_3";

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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("listings").where("status", "==", "ACTIVE").get());
  await assertFails(unauthDb.collection("conversations").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("reviews").where("visibility", "==", "PUBLIC").get());
  await assertFails(
    unauthDb.collection("listings").doc("item_1").set({
      sellerId: ALICE_UID,
      sellerName: "سارة",
      title: "طاولة خشب",
      description: "طاولة بحالة ممتازة",
      price: 250,
      currency: "ر.س",
      category: "FURNITURE",
      condition: "USED",
      city: "الرياض",
      status: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profiles: owner create/update succeeds; cross-user update and list scraping fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد العتيبي",
      city: "الرياض",
      bio: "متجر الحرف اليدوية",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update with profileCompleted succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      city: "جدة",
      profileCompleted: true,
      updatedAt: pastDate(1000),
    })
  );

  // Another signed-in user can read single public profile (no PII)
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());

  // Cross-user list scraping fails; owner-scoped query succeeds
  await assertFails(bobDb.collection("users").get());
  await assertSucceeds(aliceDb.collection("users").where("userId", "==", ALICE_UID).get());

  // Cross-user update and ghost field fail
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "مخترق",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Listings: Kotlin-aligned create, update, filtered queries, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("listings").doc("listing_1").set({
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      title: "آيفون 14 نظيف",
      description: "استخدام خفيف مع الكرتون والشاحن الأصلي",
      price: 2100,
      currency: "ر.س",
      category: "ELECTRONICS",
      condition: "USED",
      offerType: "SALE_OR_EXCHANGE",
      exchangeWanted: "سامسونج S24 أو جهاز لوحي",
      city: "الرياض",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Pure exchange listing with price 0 succeeds; invalid offerType fails
  await assertSucceeds(
    bobDb.collection("listings").doc("listing_exchange").set({
      sellerId: BOB_UID,
      sellerName: "خالد",
      title: "دراجة هوائية رياضية",
      description: "بحالة ممتازة للتبادل فقط",
      price: 0,
      currency: "ر.س",
      category: "SMALL_BUSINESS",
      condition: "USED",
      offerType: "EXCHANGE",
      exchangeWanted: "ساعة ذكية",
      city: "جدة",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("listings").doc("listing_invalid_offer").set({
      sellerId: BOB_UID,
      sellerName: "خالد",
      title: "إعلان غير صالح",
      description: "نوع عرض غير مدعوم",
      price: 0,
      currency: "ر.س",
      category: "FURNITURE",
      condition: "USED",
      offerType: "INVALID_TYPE",
      city: "جدة",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId "id" key inside document payload
  await assertFails(
    aliceDb.collection("listings").doc("listing_bad").set({
      id: "listing_bad",
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      title: "كرسي مكتب",
      description: "كرسي مريح للعمل",
      price: 180,
      currency: "ر.س",
      category: "FURNITURE",
      condition: "USED",
      city: "جدة",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("listings").doc("listing_future").set({
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      title: "سماعة لاسلكية",
      description: "جديدة بالكرتون",
      price: 120,
      currency: "ر.س",
      category: "ELECTRONICS",
      condition: "NEW",
      city: "الدمام",
      status: "ACTIVE",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Filtered queries succeed; unfiltered fails
  await assertSucceeds(bobDb.collection("listings").where("status", "==", "ACTIVE").get());
  await assertSucceeds(aliceDb.collection("listings").where("sellerId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("listings").get());

  // Cross-user edit fails
  await assertFails(
    bobDb.collection("listings").doc("listing_1").update({
      price: 1,
      updatedAt: pastDate(500),
    })
  );

  // Seller marks listing SOLD
  await assertSucceeds(
    aliceDb.collection("listings").doc("listing_1").update({
      status: "SOLD",
      updatedAt: pastDate(500),
    })
  );

  // Buyer can no longer read SOLD listing directly, seller still can
  await assertFails(bobDb.collection("listings").doc("listing_1").get());
  await assertSucceeds(aliceDb.collection("listings").doc("listing_1").get());
});

test("Conversations & Messages: atomic batch create, participant isolation, and orphaned write rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("listings").doc("listing_sofa").set({
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      title: "كنبة زاوية حديثة",
      description: "كنبة مريحة بحالة ممتازة جداً",
      price: 950,
      currency: "ر.س",
      category: "FURNITURE",
      condition: "USED",
      city: "الرياض",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  const convId = `listing_sofa_${BOB_UID}`;

  // Orphaned conversation (missing listing) fails
  await assertFails(
    bobDb.collection("conversations").doc(`missing_${BOB_UID}`).set({
      listingId: "missing",
      listingTitle: "منتج غير موجود",
      listingPrice: 100,
      listingCity: "الرياض",
      buyerId: BOB_UID,
      buyerName: "خالد",
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      participantIds: [BOB_UID, ALICE_UID],
      lastMessage: "مرحبا",
      lastSenderId: BOB_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Self-chat (buyer == seller) fails
  await assertFails(
    aliceDb.collection("conversations").doc(`listing_sofa_${ALICE_UID}`).set({
      listingId: "listing_sofa",
      listingTitle: "كنبة زاوية حديثة",
      listingPrice: 950,
      listingCity: "الرياض",
      buyerId: ALICE_UID,
      buyerName: "أحمد",
      sellerId: ALICE_UID,
      sellerName: "أحمد",
      participantIds: [ALICE_UID, ALICE_UID],
      lastMessage: "مرحبا",
      lastSenderId: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Atomic batch: create conversation + first message
  const batch = bobDb.batch();
  const convRef = bobDb.collection("conversations").doc(convId);
  const msgRef = convRef.collection("messages").doc("msg_1");
  batch.set(convRef, {
    listingId: "listing_sofa",
    listingTitle: "كنبة زاوية حديثة",
    listingPrice: 950,
    listingCity: "الرياض",
    buyerId: BOB_UID,
    buyerName: "خالد",
    sellerId: ALICE_UID,
    sellerName: "أحمد",
    participantIds: [BOB_UID, ALICE_UID],
    lastMessage: "هل الكنبة ما زالت متوفرة؟",
    lastSenderId: BOB_UID,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(msgRef, {
    conversationId: convId,
    senderId: BOB_UID,
    senderName: "خالد",
    participantIds: [BOB_UID, ALICE_UID],
    text: "هل الكنبة ما زالت متوفرة؟",
    createdAt: created,
  });
  await assertSucceeds(batch.commit());

  // Seller replies and updates lastMessage
  const replyBatch = aliceDb.batch();
  replyBatch.set(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_2"), {
    conversationId: convId,
    senderId: ALICE_UID,
    senderName: "أحمد",
    participantIds: [BOB_UID, ALICE_UID],
    text: "نعم متوفرة والسعر قابل للتفاوض البسيط",
    createdAt: pastDate(2000),
  });
  replyBatch.update(aliceDb.collection("conversations").doc(convId), {
    lastMessage: "نعم متوفرة والسعر قابل للتفاوض البسيط",
    lastSenderId: ALICE_UID,
    updatedAt: pastDate(2000),
  });
  await assertSucceeds(replyBatch.commit());

  // Filtered participant queries succeed; unfiltered fail
  await assertSucceeds(
    aliceDb.collection("conversations").where("participantIds", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").get());

  // Third party (Charlie) is blocked from reading or writing
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("conversations").doc(convId).collection("messages")
      .where("participantIds", "array-contains", CHARLIE_UID)
      .get()
  );
  if (charlieSnap.size !== 0) {
    throw new Error("Expected 0 messages for Charlie");
  }
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_3").set({
      conversationId: convId,
      senderId: CHARLIE_UID,
      senderName: "متطفل",
      participantIds: [BOB_UID, ALICE_UID],
      text: "رسالة غير مصرح بها",
      createdAt: pastDate(500),
    })
  );
});

test("User Reviews: credibility ratings enforce non-self rating, 1..5 bounds, and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);

  // Self-rating fails
  await assertFails(
    aliceDb.collection("reviews").doc(`${ALICE_UID}_${ALICE_UID}`).set({
      reviewerId: ALICE_UID,
      reviewerName: "أحمد",
      targetUserId: ALICE_UID,
      rating: 5,
      comment: "أقيم نفسي",
      visibility: "PUBLIC",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid star rating (6) fails
  await assertFails(
    bobDb.collection("reviews").doc(`${BOB_UID}_${ALICE_UID}`).set({
      reviewerId: BOB_UID,
      reviewerName: "خالد",
      targetUserId: ALICE_UID,
      rating: 6,
      visibility: "PUBLIC",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid buyer-to-seller review succeeds
  await assertSucceeds(
    bobDb.collection("reviews").doc(`${BOB_UID}_${ALICE_UID}`).set({
      reviewerId: BOB_UID,
      reviewerName: "خالد",
      targetUserId: ALICE_UID,
      rating: 5,
      comment: "تعامل راقٍ وسرعة في التسليم",
      visibility: "PUBLIC",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reviewer updates their review
  await assertSucceeds(
    bobDb.collection("reviews").doc(`${BOB_UID}_${ALICE_UID}`).update({
      rating: 4,
      comment: "ممتاز جداً",
      updatedAt: pastDate(1000),
    })
  );

  // Target user cannot alter reviewer's review
  await assertFails(
    aliceDb.collection("reviews").doc(`${BOB_UID}_${ALICE_UID}`).update({
      rating: 5,
      updatedAt: pastDate(500),
    })
  );

  // Public query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("reviews").where("visibility", "==", "PUBLIC").get());
  await assertFails(aliceDb.collection("reviews").get());
});
