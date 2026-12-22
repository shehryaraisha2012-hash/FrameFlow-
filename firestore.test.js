const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_user_1";
const BOB = "bob_user_2";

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

const past = () => new Date(Date.now() - 2000);
const future = () => new Date(Date.now() + 60000);

test("Unauthenticated access denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("users").doc(ALICE).collection("projects").get());
  await assertFails(db.collection("users").doc(ALICE).collection("assets").get());
  await assertFails(db.collection("users").doc(ALICE).collection("notifications").get());
  await assertFails(db.collection("public_showcases").where("published", "==", true).get());
});

test("User profile CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      username: "alice_anim",
      displayName: "Alice Animator",
      bio: "2D animator",
      photoUrl: "",
      preferredFps: 12,
      defaultCanvasPreset: "CLASSIC_4_3",
      onionSkinOpacity: 0.32,
      darkTheme: true,
      autoSave: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      displayName: "Alice Updated",
      preferredFps: 24,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp & ghost field & cross-user read/write
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      updatedAt: future(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(bobDb.collection("users").doc(ALICE).update({ displayName: "Hacked", updatedAt: ts }));
});

test("Projects CRUD, immutable createdAt, no @DocumentId field, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past();

  const validProject = {
    userId: ALICE,
    title: "Walk Cycle",
    description: "Stick rig",
    category: "Character",
    canvasWidth: 1024,
    canvasHeight: 768,
    fps: 12,
    layerCount: 2,
    frameCount: 1,
    favorite: false,
    thumbnailColorHex: "#7C5CFC",
    sceneJson: '{"w":1024,"h":768,"fps":12,"f":[]}',
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("projects").doc("proj_1").set(validProject));

  // Reject storing redundant "id" field
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("projects").doc("proj_bad").set({
      ...validProject,
      id: "proj_bad",
    })
  );

  // Owner list succeeds on empty/populated subcollection
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("projects").get());

  // Cross-user list & get denied
  await assertFails(bobDb.collection("users").doc(ALICE).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("projects").doc("proj_1").get());

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("projects").doc("proj_1").update({
      title: "Walk Cycle v2",
      fps: 24,
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("projects").doc("proj_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("User Assets CRUD, category allowlist, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("assets").doc("asset_1").set({
      userId: ALICE,
      name: "My Hero",
      category: "User Uploads",
      fileType: "PNG",
      keywords: "hero, custom",
      imageBase64: "iVBORw0KGgo=",
      favorite: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid category fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("assets").doc("asset_2").set({
      userId: ALICE,
      name: "Bad",
      category: "UnknownCategory",
      fileType: "PNG",
      favorite: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Mark used & favorite succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("assets").doc("asset_1").update({
      favorite: true,
      lastUsedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or delete Alice's asset
  await assertFails(bobDb.collection("users").doc(ALICE).collection("assets").doc("asset_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("assets").doc("asset_1").delete());
});

test("Notifications CRUD and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("notifications").doc("n_1").set({
      userId: ALICE,
      title: "AI Ready",
      message: "Generated 8 frames",
      kind: "AI",
      read: false,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("notifications").doc("n_1").update({
      read: true,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE).collection("notifications").doc("n_1").get());
});

test("Public Showcases require filtered query and enforce atomic like delta", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past();

  await assertSucceeds(
    aliceDb.collection("public_showcases").doc("sc_1").set({
      authorUid: ALICE,
      authorName: "Alice",
      title: "Leap Study",
      category: "Action",
      fps: 12,
      frameCount: 8,
      likeCount: 0,
      published: true,
      accentHex: "#22D3EE",
      sceneJson: '{"w":1024,"h":768,"fps":12,"f":[]}',
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query matches rule predicate
  await assertSucceeds(bobDb.collection("public_showcases").where("published", "==", true).get());

  // Unfiltered list query denied
  await assertFails(bobDb.collection("public_showcases").get());

  // Bob can increment likeCount by +1
  await assertSucceeds(
    bobDb.collection("public_showcases").doc("sc_1").update({
      likeCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot jump likeCount by +50 or edit title or delete
  await assertFails(
    bobDb.collection("public_showcases").doc("sc_1").update({
      likeCount: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("public_showcases").doc("sc_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("public_showcases").doc("sc_1").delete());

  // Author can delete own showcase
  await assertSucceeds(aliceDb.collection("public_showcases").doc("sc_1").delete());
});
