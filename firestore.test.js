const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CHARLIE_UID = "charlie_uid_003";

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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("user_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("stickers").where("publicPack", "==", true).get());
  await assertFails(
    unauthDb.collection("statuses").doc("st_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorColorHex: "#00E676",
      caption: "Hello",
      bgHex: "#102027",
      viewCount: 0,
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("UserAccount PII isolation & UserProfile directory discovery", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      darkMode: "DARK",
      notificationsEnabled: true,
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceKey==",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot read Alice's private user account (PII)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Alice writes non-PII public profile
  await assertSucceeds(
    aliceDb.collection("user_profiles").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      about: "Disponible en PulsarChat",
      avatarColorHex: "#00E676",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceKey==",
      discoverable: true,
      online: true,
      lastSeenAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Filtered discovery query succeeds; unfiltered list fails
  await assertSucceeds(bobDb.collection("user_profiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("user_profiles").get());

  // Bob cannot update Alice's profile
  await assertFails(
    bobDb.collection("user_profiles").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Conversations, Fan-out Inbox, Key Envelopes & E2EE Messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Create group conversation + fan-out inbox entries
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").set({
      kind: "GROUP",
      title: "Equipo Pulsar",
      description: "Chat cifrado",
      creatorUid: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID],
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("inbox").doc("conv_1").set({
      convId: "conv_1",
      title: "Equipo Pulsar",
      kind: "GROUP",
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageCiphertext: "base64cipher==",
      lastMessageIv: "base64iv==",
      lastMessageType: "TEXT",
      lastSenderUid: ALICE_UID,
      lastSenderName: "Alice",
      unreadCount: 1,
      e2eeVerified: true,
      peerUid: "",
      peerPublicKeyBase64: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Key envelope for Bob
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").collection("key_envelopes").doc(BOB_UID).set({
      convId: "conv_1",
      memberUid: BOB_UID,
      senderUid: ALICE_UID,
      senderPublicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAliceKey==",
      wrappedKeyBase64: "wrappedRoomKeyBase64==",
      ivBase64: "iv123456==",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Send E2EE message
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      convId: "conv_1",
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      ciphertextBase64: "encryptedPayload==",
      ivBase64: "ivBase64==",
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob can list messages using aligned memberUids filter
  await assertSucceeds(
    bobDb.collection("conversations").doc("conv_1").collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Non-member Charlie cannot read Alice/Bob messages or run unfiltered/cross-user queries
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_2").set({
      convId: "conv_1",
      senderUid: CHARLIE_UID,
      senderName: "Charlie",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      messageType: "TEXT",
      ciphertextBase64: "intrusion==",
      ivBase64: "iv==",
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Animated Sound Stickers enforce strict 20-second (20000ms) maximum", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  // Exactly 20000ms succeeds
  await assertSucceeds(
    aliceDb.collection("stickers").doc("stk_valid").set({
      creatorUid: ALICE_UID,
      creatorName: "Alice",
      title: "Pulso Max",
      emoji: "🔊",
      imageBase64: "",
      bgHex: "#00E676",
      motion: "NEON_WAVE",
      soundType: "SYNTH_CHIME",
      audioBase64: "",
      durationMs: 20000,
      publicPack: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // 20001ms exceeds 20s limit and MUST fail
  await assertFails(
    aliceDb.collection("stickers").doc("stk_too_long").set({
      creatorUid: ALICE_UID,
      creatorName: "Alice",
      title: "Too Long",
      emoji: "🔊",
      imageBase64: "",
      bgHex: "#00E676",
      motion: "BOUNCE",
      soundType: "SYNTH_CHIME",
      audioBase64: "",
      durationMs: 20001,
      publicPack: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Message with stickerDurationMs > 20000 must fail
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_self").set({
      kind: "SELF",
      title: "Mis Notas",
      description: "",
      creatorUid: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID],
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("conversations").doc("conv_self").collection("messages").doc("msg_stk_bad").set({
      convId: "conv_self",
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID],
      messageType: "STICKER",
      ciphertextBase64: "enc==",
      ivBase64: "iv==",
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      stickerDurationMs: 25000,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Statuses and Call Signaling Terminal Locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 4000);

  // Status create & viewCount increment
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorColorHex: "#00E676",
      caption: "¡Probando PulsarChat!",
      bgHex: "#0D3B2E",
      viewCount: 0,
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Bob cannot hijack caption
  await assertFails(
    bobDb.collection("statuses").doc("st_1").update({
      caption: "Spoofed",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Call signaling + terminal state lock
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerName: "Alice",
      calleeUid: BOB_UID,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      convId: "conv_1",
      callType: "VIDEO",
      status: "RINGING",
      e2eeFingerprint: "A9F3-7B21",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Once ENDED, cannot transition back to CONNECTED
  await assertFails(
    aliceDb.collection("calls").doc("call_1").update({
      status: "CONNECTED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
