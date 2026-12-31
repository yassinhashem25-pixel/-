const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_engineer_123";
const BOB_UID = "bob_engineer_456";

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

// --- UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated user: cannot read or write profiles or shift_notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("shift_notes").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shift_notes")
      .doc("note_1")
      .set({
        userId: ALICE_UID,
        title: "Stand 1 check",
        resolved: false,
        createdAt: now,
        updatedAt: now,
      })
  );
});

// --- USER PROFILE SECURITY & PARITY ---

test("Authenticated owner: valid UserProfile create, update, and get succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "مهندس خط ١",
      lastVisitedUrl: "https://gleaming-daifuku-53b054.netlify.app/",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastVisitedUrl: "https://gleaming-daifuku-53b054.netlify.app/#stand-1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject listing all users collection
  await assertFails(aliceDb.collection("users").get());

  // Reject shadow field injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// --- SHIFT NOTES SECURITY & KOTLIN PAYLOAD PARITY ---

test("Authenticated owner: valid Kotlin ShiftNote create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("shift_notes");
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list succeeds (matches observeShiftNotes)
  await assertSucceeds(notesRef.orderBy("createdAt", "desc").get());

  // Create without optional fields (nulls stripped via filterValues)
  await assertSucceeds(
    notesRef.doc("note_minimal").set({
      userId: ALICE_UID,
      title: "فحص مقاس 10 - ستاند 1H",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create with optional note & pageUrl (NO @DocumentId `id` field)
  await assertSucceeds(
    notesRef.doc("note_full").set({
      userId: ALICE_UID,
      title: "متابعة جودة الدرفلة",
      note: "العينة مطابقة للمواصفات القياسية",
      pageUrl: "https://gleaming-daifuku-53b054.netlify.app/",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update toggling resolved status (mirrors toggleResolved in Kotlin)
  await assertSucceeds(
    notesRef.doc("note_full").update({
      resolved: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete own note
  await assertSucceeds(notesRef.doc("note_minimal").delete());
});

test("ShiftNote validation rejects bad payloads, extra @DocumentId id key, future timestamps, and oversized strings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("shift_notes");
  const created = new Date(Date.now() - 5000);

  // Reject including `@DocumentId` id field in write payload
  await assertFails(
    notesRef.doc("note_with_id").set({
      id: "note_with_id",
      userId: ALICE_UID,
      title: "Invalid extra id",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject spoofed userId
  await assertFails(
    notesRef.doc("note_spoof").set({
      userId: BOB_UID,
      title: "Spoofed owner",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp (> request.time)
  await assertFails(
    notesRef.doc("note_future").set({
      userId: ALICE_UID,
      title: "Future timestamp",
      resolved: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject empty or oversized title (> 100 chars)
  await assertFails(
    notesRef.doc("note_empty").set({
      userId: ALICE_UID,
      title: "",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    notesRef.doc("note_long").set({
      userId: ALICE_UID,
      title: "x".repeat(101),
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      createdAt: created,
      updatedAt: created,
    });
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("shift_notes")
      .doc("bob_note")
      .set({
        userId: BOB_UID,
        title: "Bob private note",
        resolved: false,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("shift_notes").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("shift_notes")
      .doc("bob_note")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("shift_notes")
      .doc("bob_note")
      .update({
        resolved: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("shift_notes")
      .doc("bob_note")
      .delete()
  );
});
