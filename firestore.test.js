const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_customer_1";
const BOB_UID = "bob_customer_2";
const PROVIDER_UID = "provider_desk_1";
const ADMIN_UID = "bootstrapped_admin_1";
const ADMIN_EMAIL = "manu9611012340@gmail.com";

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

function serverNow() {
  return new Date(Date.now() - 1000);
}

function validProfile(uid) {
  const ts = serverNow();
  return {
    userId: uid,
    email: `${uid}@example.com`,
    name: "Alice Sharma",
    mobileNumber: "+919876543210",
    whatsappLink: "https://wa.me/+919876543210",
    address: "42 MG Road, Indiranagar",
    location: "Bengaluru, KA",
    googleMapsLink: "https://www.google.com/maps/search/?api=1&query=12.971599,77.594566",
    registrationCompleted: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validBooking(uid, overrides = {}) {
  const ts = serverNow();
  return {
    userId: uid,
    bookingCode: "QS-102938",
    serviceId: "service_1",
    serviceName: "Delivery Service",
    customerName: "Alice Sharma",
    customerMobile: "+919876543210",
    customerWhatsappLink: "https://wa.me/+919876543210",
    customerAddress: "42 MG Road, Indiranagar",
    customerLocation: "Bengaluru, KA",
    customerGoogleMapsLink: "https://www.google.com/maps/search/?api=1&query=12.971599,77.594566",
    notes: "Deliver before 6 PM",
    providerWhatsapp: "https://wa.me/+919900112233",
    assignedProviderUid: PROVIDER_UID,
    status: "PENDING",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("1. Unauthenticated caller cannot read or write profiles, admin_settings, or bookings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("admin_settings").doc("whatsapp_config").get());
  await assertFails(unauthDb.collection("bookings").get());
});

test("2. Customer profile & https://wa.me/+91 prefix validation, plus shadow ghost field block", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );

  // Invalid WhatsApp link without https://wa.me/+91 prefix is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      whatsappLink: "https://example.com/bad",
      updatedAt: new Date(),
    })
  );

  // Valid edit with https://wa.me/+91 prefix and Google Maps GPS link succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Alice S. Updated",
      mobileNumber: "+919876500000",
      whatsappLink: "https://wa.me/+919876500000",
      address: "88 Residency Road",
      location: "Koramangala, Bengaluru",
      googleMapsLink: "https://www.google.com/maps/search/?api=1&query=12.935192,77.624481",
      updatedAt: new Date(),
    })
  );

  // Invalid non-Google-Maps URL in googleMapsLink is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      googleMapsLink: "https://evil.example.com/phishing",
      updatedAt: new Date(),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(),
    })
  );
});

test("3. PII Isolation: Cross-user Bob cannot read Alice's profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID));
  });
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("4. Realtime Admin Settings & Service Configs enforce https://wa.me/+91 prefix & identity", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ts = serverNow();
  // Admin settings with https://wa.me/+91 and newsPageLink succeeds
  await assertSucceeds(
    adminDb.collection("admin_settings").doc("whatsapp_config").set({
      settingId: "whatsapp_config",
      whatsappPrefix: "https://wa.me/+91",
      defaultWhatsappLink: "https://wa.me/+919900112233",
      businessName: "Ads Pro",
      autoFollowUpEnabled: true,
      newsPageLink: "https://www.youtube.com/@cnews",
      updatedByUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update of newsPageLink and newsPageIconBase64 succeeds
  await assertSucceeds(
    adminDb.collection("admin_settings").doc("whatsapp_config").update({
      newsPageLink: "https://cnews.example.com/live",
      newsPageIconBase64: "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=",
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(),
    })
  );

  // Oversized newsPageIconBase64 (> 400000 chars) is rejected
  await assertFails(
    adminDb.collection("admin_settings").doc("whatsapp_config").update({
      newsPageIconBase64: "B".repeat(400005),
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(),
    })
  );

  // Oversized newsPageLink (> 500 chars) is rejected
  await assertFails(
    adminDb.collection("admin_settings").doc("whatsapp_config").update({
      newsPageLink: "https://example.com/" + "a".repeat(500),
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(),
    })
  );

  // Service config missing https://wa.me/+91 prefix fails
  await assertFails(
    adminDb.collection("service_configs").doc("service_1").set({
      serviceId: "service_1",
      serviceName: "Delivery Service",
      whatsappLink: "https://wa.me/919900112233",
      whatsappNumber: "+919900112233",
      providerName: "Ads Pro Express",
      providerUid: ADMIN_UID,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Service config with https://wa.me/+91 prefix, instantCallNumber, custom serviceName & uploaded iconBase64 succeeds
  await assertSucceeds(
    adminDb.collection("service_configs").doc("service_1").set({
      serviceId: "service_1",
      serviceName: "Express Delivery",
      whatsappLink: "https://wa.me/+919900112233",
      whatsappNumber: "+919900112233",
      instantCallNumber: "+919876543210",
      providerName: "Ads Pro Express",
      providerUid: ADMIN_UID,
      iconBase64: "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=",
      sortOrder: 1,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Updating only instantCallNumber on service_1 succeeds
  await assertSucceeds(
    adminDb.collection("service_configs").doc("service_1").update({
      instantCallNumber: "+919876500001",
      providerUid: ADMIN_UID,
      updatedAt: new Date(),
    })
  );

  // Oversized instantCallNumber (> 30 chars) is rejected
  await assertFails(
    adminDb.collection("service_configs").doc("service_1").update({
      instantCallNumber: "+91987654321012345678901234567890",
      providerUid: ADMIN_UID,
      updatedAt: new Date(),
    })
  );

  // Adding a brand-new custom service with Gallery iconBase64, instantCallNumber & Service Name succeeds
  await assertSucceeds(
    adminDb.collection("service_configs").doc("service_custom_plumbing").set({
      serviceId: "service_custom_plumbing",
      serviceName: "Plumbing Service",
      whatsappLink: "https://wa.me/+919876543210",
      whatsappNumber: "+919876543210",
      instantCallNumber: "9876543210",
      providerName: "Plumbing Service Provider",
      providerUid: ADMIN_UID,
      iconBase64: "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=",
      sortOrder: 13,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Oversized iconBase64 (> 400000 chars) is rejected by security rules
  await assertFails(
    adminDb.collection("service_configs").doc("service_custom_huge").set({
      serviceId: "service_custom_huge",
      serviceName: "Huge Icon",
      whatsappLink: "https://wa.me/+919876543210",
      whatsappNumber: "+919876543210",
      providerName: "Provider",
      providerUid: ADMIN_UID,
      iconBase64: "A".repeat(400005),
      sortOrder: 14,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Email spoofing test on /admins collection: unverified email cannot grant admin membership
  const spoofedDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofedDb.collection("admins").doc(BOB_UID).set({
      adminId: BOB_UID,
      email: "bob@example.com",
      grantedBy: BOB_UID,
      createdAt: ts,
    })
  );
});

test("5. Booking Gate: Unregistered user cannot create a booking; registered user can", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(
    aliceDb.collection("bookings").doc("booking_1").set(validBooking(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );

  await assertFails(
    aliceDb
      .collection("bookings")
      .doc("booking_shortcut")
      .set(validBooking(ALICE_UID, { status: "CONFIRMED" }))
  );

  await assertSucceeds(
    aliceDb.collection("bookings").doc("booking_1").set(validBooking(ALICE_UID))
  );
});

test("6. Query Trust Test & Provider Confirmation/Rejection with Terminal State Locking", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID));
    await ctx.firestore().collection("bookings").doc("booking_1").set(validBooking(ALICE_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const providerDb = testEnv.authenticatedContext(PROVIDER_UID).firestore();

  await assertFails(aliceDb.collection("bookings").get());
  await assertSucceeds(
    aliceDb.collection("bookings").where("userId", "==", ALICE_UID).get()
  );

  await assertFails(bobDb.collection("bookings").doc("booking_1").get());
  await assertSucceeds(
    providerDb.collection("bookings").doc("booking_1").update({
      status: "CONFIRMED",
      providerResponseNote: "Driver arriving in 15 mins",
      respondedBy: "Delivery Provider",
      updatedAt: new Date(),
    })
  );

  await assertFails(
    providerDb.collection("bookings").doc("booking_1").update({
      status: "REJECTED",
      updatedAt: new Date(),
    })
  );
});

test("7. Admin JSON Backup/Restore: Verified Admin can list & restore /users and /bookings, while non-admins remain blocked", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = serverNow();

  // Admin saves Firestore settings toggles (offlinePersistenceEnabled & realtimeAutoSyncEnabled)
  await assertSucceeds(
    adminDb.collection("admin_settings").doc("whatsapp_config").set({
      settingId: "whatsapp_config",
      whatsappPrefix: "https://wa.me/+91",
      defaultWhatsappLink: "https://wa.me/+919900112233",
      businessName: "Ads Pro",
      autoFollowUpEnabled: true,
      offlinePersistenceEnabled: false,
      realtimeAutoSyncEnabled: true,
      updatedByUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Verified Admin can restore Alice's user profile and booking from JSON backup
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );
  await assertSucceeds(
    adminDb
      .collection("bookings")
      .doc("booking_restored_1")
      .set(validBooking(ALICE_UID, { status: "CONFIRMED", respondedBy: "Admin Restore" }))
  );

  // Verified Admin can list all /users and /bookings for JSON export
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("bookings").get());

  // Non-admin Bob still CANNOT list /users or restore Alice's profile
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );
});

test("8. Service Card List Menus (e.g. Taxi) & Profile Cards enforce validation, ownership, and photo size caps", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = serverNow();

  // Unauthenticated caller cannot read or list menus or profile cards
  await assertFails(unauthDb.collection("service_card_menus").get());
  await assertFails(unauthDb.collection("service_profile_cards").get());

  // Alice (or Admin) can create a "Taxi" Service Card Menu with menu_ prefix
  await assertSucceeds(
    aliceDb.collection("service_card_menus").doc("menu_taxi").set({
      menuId: "menu_taxi",
      menuName: "Taxi",
      ownerUid: ALICE_UID,
      sortOrder: 1,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Menu ID without menu_ prefix is rejected
  await assertFails(
    aliceDb.collection("service_card_menus").doc("bad_taxi").set({
      menuId: "bad_taxi",
      menuName: "Taxi",
      ownerUid: ALICE_UID,
      sortOrder: 1,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can create Profile Cards inside "menu_taxi" with photo, name, details, and mobileNumber
  await assertSucceeds(
    aliceDb.collection("service_profile_cards").doc("card_driver_1").set({
      cardId: "card_driver_1",
      menuId: "menu_taxi",
      name: "Rajesh Kumar",
      details: "Swift Dzire AC • 24/7 Airport & Outstation",
      mobileNumber: "+919876543210",
      photoBase64: "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=",
      ownerUid: ALICE_UID,
      sortOrder: 1,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Profile card with invalid mobile (< 6 chars) or oversized photoBase64 is rejected
  await assertFails(
    aliceDb.collection("service_profile_cards").doc("card_bad_mobile").set({
      cardId: "card_bad_mobile",
      menuId: "menu_taxi",
      name: "Short Mobile",
      details: "Test",
      mobileNumber: "123",
      ownerUid: ALICE_UID,
      sortOrder: 2,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("service_profile_cards").doc("card_huge_photo").set({
      cardId: "card_huge_photo",
      menuId: "menu_taxi",
      name: "Huge Photo",
      details: "Test",
      mobileNumber: "+919876543210",
      photoBase64: "A".repeat(400005),
      ownerUid: ALICE_UID,
      sortOrder: 3,
      isActive: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Signed-in customer Bob can read/list menus and profile cards for calling, but CANNOT modify or delete Alice's card
  await assertSucceeds(bobDb.collection("service_card_menus").get());
  await assertSucceeds(bobDb.collection("service_profile_cards").get());
  await assertFails(
    bobDb.collection("service_profile_cards").doc("card_driver_1").update({
      mobileNumber: "+910000000000",
      updatedAt: new Date(),
    })
  );
  await assertFails(
    bobDb.collection("service_profile_cards").doc("card_driver_1").delete()
  );

  // Verified Admin can update and delete any menu/card
  await assertSucceeds(
    adminDb.collection("service_profile_cards").doc("card_driver_1").update({
      details: "Updated Airport & Local Cab",
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(
    adminDb.collection("service_profile_cards").doc("card_driver_1").delete()
  );
});


