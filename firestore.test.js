const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const ADMIN_UID = "admin_uid_3";
const ADMIN_EMAIL = "ysnewsmartcollection@gmail.com";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated requests are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("dynamic_qrs").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("dynamic_resolutions").doc("abc123").get());
  await assertFails(unauth.collection("audit_logs").get());
});

test("User profile enforces self-only read/create and blocks role self-escalation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Self-escalation to admin must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "admin",
      plan: "free",
      analyticsConsent: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid free user create succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "user",
      plan: "free",
      analyticsConsent: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's profile
  await assertFails(bob.collection("users").doc(ALICE_UID).get());

  // Alice cannot update her own role or plan
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      plan: "enterprise",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice can update displayName and analyticsConsent
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice R",
      analyticsConsent: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Dynamic QR and resolution lifecycle enforces ownership, filtered queries, and valid updates", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("dynamic_qrs").doc("qr_1").set({
      userId: ALICE_UID,
      shortCode: "syqr_launch1",
      title: "Launch Link",
      category: "WEBSITE",
      codeFormat: "SYQR_STARMOON",
      destinationUrl: "https://syqr.io",
      businessName: "SYQR",
      contactPhone: "",
      contactEmail: "",
      campaignName: "Q4",
      active: true,
      expiresAtEpochMs: 0,
      passwordProtected: false,
      passwordHash: "",
      scanCount: 0,
      sharedWithEmails: ["bob@example.com"],
      signatureHex: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("dynamic_resolutions").doc("syqr_launch1").set({
      qrId: "qr_1",
      ownerId: ALICE_UID,
      title: "Launch Link",
      destinationUrl: "https://syqr.io",
      businessName: "SYQR",
      contactPhone: "",
      contactEmail: "",
      campaignName: "Q4",
      active: true,
      expiresAtEpochMs: 0,
      passwordProtected: false,
      passwordHash: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered list on dynamic_qrs fails
  await assertFails(alice.collection("dynamic_qrs").get());

  // Filtered owner query succeeds
  await assertSucceeds(alice.collection("dynamic_qrs").where("userId", "==", ALICE_UID).get());

  // Shared user query succeeds when email_verified == true
  await assertSucceeds(bob.collection("dynamic_qrs").where("sharedWithEmails", "array-contains", "bob@example.com").get());

  // Bob can resolve shortCode by direct get, but cannot list dynamic_resolutions or edit Alice's QR
  await assertSucceeds(bob.collection("dynamic_resolutions").doc("syqr_launch1").get());
  await assertFails(bob.collection("dynamic_resolutions").get());
  await assertFails(bob.collection("dynamic_qrs").doc("qr_1").update({ destinationUrl: "https://evil.com" }));

  // Bob can record a scanCount increment of +1 and consented analytics event
  await assertSucceeds(
    bob.collection("dynamic_qrs").doc("qr_1").update({
      scanCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    bob.collection("dynamic_qrs").doc("qr_1").collection("analytics").doc("evt_1").set({
      ownerId: ALICE_UID,
      scannerUid: BOB_UID,
      deviceModel: "Pixel 9",
      osVersion: "Android 16",
      regionLabel: "US-West",
      consentGranted: true,
      scannedAt: new Date(Date.now() - 500),
    })
  );

  // Alice can update destinationUrl while preserving createdAt
  await assertSucceeds(
    alice.collection("dynamic_qrs").doc("qr_1").update({
      destinationUrl: "https://syqr.io/v2",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Tampering createdAt fails
  await assertFails(
    alice.collection("dynamic_qrs").doc("qr_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("User-scoped saved_codes and scan_history isolate cross-user access", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("saved_codes").doc("code_1").set({
      userId: ALICE_UID,
      title: "My Wi-Fi",
      qrType: "WIFI",
      codeFormat: "SYQR_STARMOON",
      payload: "WIFI:T:WPA;S:Home;P:pass;H:false;;",
      fgColorHex: "#00F0FF",
      bgColorHex: "#04060F",
      eccLevel: "MEDIUM",
      favorite: true,
      encrypted: false,
      signed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("saved_codes").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("saved_codes").get());
});

test("Admin RBAC requires verified email and blocks spoofed unverified email", async () => {
  const spoofedAdmin = testEnv.authenticatedContext(BOB_UID, {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdmin = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Spoofed unverified admin cannot write admin_config
  await assertFails(
    spoofedAdmin.collection("admin_config").doc("global").set({
      maxDynamicQrsFree: 25,
      allowExperimentalSyqr: true,
      minAppVersion: "1.0",
      maintenanceMode: false,
      announcement: "Spoof",
      updatedAt: now,
    })
  );

  // Verified admin succeeds
  await assertSucceeds(
    realAdmin.collection("admin_config").doc("global").set({
      maxDynamicQrsFree: 25,
      allowExperimentalSyqr: true,
      minAppVersion: "1.0",
      maintenanceMode: false,
      announcement: "SYQR v1.0 Live",
      updatedAt: now,
    })
  );
});
