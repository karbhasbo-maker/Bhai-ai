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

function validPrefs(userId, now) {
  return {
    userId,
    language: "ENGLISH",
    voiceEnabled: true,
    speechRate: 1.0,
    speechPitch: 1.0,
    honorific: "Boss",
    directCallEnabled: false,
    hapticsEnabled: true,
    conciseVoiceMode: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validSession(userId, now) {
  return {
    userId,
    title: "Morning Briefing",
    language: "HINDI",
    previewText: "Namaste Boss, ready to assist.",
    messageCount: 1,
    createdAt: now,
    updatedAt: now,
  };
}

function validReminder(userId, now) {
  return {
    userId,
    title: "Call Mom",
    notes: "Ask about dinner",
    dueAtMillis: Date.now() + 3600000,
    dueLabel: "Today, 8:00 PM",
    completed: false,
    systemAlarmSet: true,
    language: "ENGLISH",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("messages").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("reminders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tool_logs").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set(validReminder(ALICE_UID, now))
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").set(validPrefs(ALICE_UID, now))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set(validReminder(ALICE_UID, now))
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("reminders").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").delete());
});

test("Preferences create, partial update, shadow-field & future timestamp checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").set(validPrefs(ALICE_UID, now))
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").update({
      language: "ASSAMESE",
      speechRate: 1.2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main2").set(
      validPrefs(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject invalid language enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("main").update({
      language: "FRENCH",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Sessions and messages support Kotlin queries and enforce immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Empty subcollection list must succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").where("sessionId", "==", "sess_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").set(validSession(ALICE_UID, now))
  );

  // Valid message create without optional actionSummary and without @DocumentId id
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "USER",
      content: "Namaste Jarvis",
      language: "HINDI",
      actionStatus: "NONE",
      createdAt: now,
    })
  );

  // Valid assistant message with actionSummary
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "ASSISTANT",
      content: "Opening dialer for Boss.",
      language: "ENGLISH",
      actionSummary: "Opened phone dialer",
      actionStatus: "COMPLETED",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' field in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_3").set({
      id: "msg_3",
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "USER",
      content: "Bad payload",
      language: "ENGLISH",
      actionStatus: "NONE",
      createdAt: now,
    })
  );

  // Messages are immutable on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").update({
      content: "Tampered",
    })
  );

  // Query by sessionId succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").where("sessionId", "==", "sess_1").get()
  );

  // Tool log create succeeds and update fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tool_logs").doc("log_1").set({
      userId: ALICE_UID,
      toolName: "open_dialer",
      summary: "Prepared call to Mom",
      status: "COMPLETED",
      details: "tel:+919876543210",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tool_logs").doc("log_1").update({
      status: "FAILED",
    })
  );
});

test("Reminders partial update and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set(validReminder(ALICE_UID, now))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject oversized title
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_2").set({
      ...validReminder(ALICE_UID, now),
      title: "x".repeat(201),
    })
  );

  // Reject invalid document ID poisoning
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bad id!@#").set(validReminder(ALICE_UID, now))
  );
});
