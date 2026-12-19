const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

function makeConversationPayload(uid, created) {
  return {
    userId: uid,
    title: "New Studio Chat",
    modelId: "gemini-4-hydrogen",
    systemInstruction: "You are a concise coding partner.",
    thinkingLevel: "LOW",
    temperature: 0.7,
    lastMessagePreview: "",
    messageCount: 0,
    pinned: false,
    createdAt: created,
    updatedAt: created,
  };
}

test("Unauthenticated users cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set(makeConversationPayload(ALICE_UID, now))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/artifacts`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/presets`).get());
});

test("Owner can create, list, partially update, and delete conversations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 2000);
  const convRef = aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1");

  await assertSucceeds(convRef.set(makeConversationPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).orderBy("updatedAt", "desc").get()
  );
  await assertSucceeds(
    convRef.update({
      title: "Architecture notes",
      pinned: true,
      messageCount: 2,
      lastMessagePreview: "Here is a lean Kotlin structure...",
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(convRef.update({ createdAt: updated, updatedAt: updated }));
  // Reject invalid modelId
  await assertFails(convRef.update({ modelId: "gemini-1.5-pro", updatedAt: updated }));
  // Reject future timestamp
  await assertFails(convRef.update({ title: "Future", updatedAt: new Date(Date.now() + 60000) }));
  // Reject shadow ghost field
  await assertFails(convRef.update({ isAdmin: true, updatedAt: updated }));
  // Reject @DocumentId field inside payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_2").set({
      id: "conv_2",
      ...makeConversationPayload(ALICE_UID, created),
    })
  );

  await assertSucceeds(convRef.delete());
});

test("Cross-user access to conversations, messages, artifacts, and presets is denied", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").set(makeConversationPayload(BOB_UID, now));
    await db.collection(`users/${BOB_UID}/conversations/bob_conv/messages`).doc("m1").set({
      userId: BOB_UID,
      conversationId: "bob_conv",
      role: "user",
      text: "Private prompt",
      modelUsed: "",
      hasAttachment: false,
      createdAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations/bob_conv/messages`).get());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").update({ title: "Hijack", updatedAt: now })
  );
});

test("Messages enforce schema, conversationId match, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);
  const msgRef = aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1");

  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      text: "Write a Compose card",
      modelUsed: "",
      hasAttachment: false,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).orderBy("createdAt", "asc").get()
  );

  // Updates are forbidden on messages
  await assertFails(msgRef.update({ text: "Tampered" }));

  // Mismatched conversationId is rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_2").set({
      userId: ALICE_UID,
      conversationId: "other_conv",
      role: "model",
      text: "Hello",
      modelUsed: "gemini-4-hydrogen",
      hasAttachment: false,
      createdAt: now,
    })
  );
});

test("Artifacts and Presets allow owner CRUD and reject invalid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 4000);
  const artRef = aliceDb.collection(`users/${ALICE_UID}/artifacts`).doc("art_1");

  await assertSucceeds(
    artRef.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      title: "Sample Kotlin",
      language: "kotlin",
      content: "fun main() = println(\"Studio\")",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    artRef.update({ title: "Updated Kotlin", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(artRef.update({ title: "", updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(artRef.delete());

  const presetRef = aliceDb.collection(`users/${ALICE_UID}/presets`).doc("preset_1");
  await assertSucceeds(
    presetRef.set({
      userId: ALICE_UID,
      name: "Kotlin Reviewer",
      systemInstruction: "Review Kotlin code for allocations and smooth 60fps performance.",
      preferredModelId: "gemini-4-hydrogen",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    presetRef.update({ name: "Android Reviewer", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertSucceeds(presetRef.delete());
});
