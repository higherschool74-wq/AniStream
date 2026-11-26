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

test("Unauthenticated user: cannot read or write watchlist or watchProgress", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchProgress").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("21").set({
      userId: ALICE_UID,
      animeId: 21,
      title: "One Piece",
      coverUrl: "https://example.com/cover.jpg",
      bannerUrl: "https://example.com/banner.jpg",
      score: 88,
      totalEpisodes: 1100,
      year: 1999,
      genres: ["Action", "Adventure"],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: valid Kotlin create, update, list, and delete on watchlist succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("16498").set({
      userId: ALICE_UID,
      animeId: 16498,
      title: "Attack on Titan",
      coverUrl: "https://example.com/aot.jpg",
      bannerUrl: "https://example.com/aot_banner.jpg",
      score: 85,
      totalEpisodes: 25,
      year: 2013,
      genres: ["Action", "Drama"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("16498").update({
      score: 86,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("16498").delete()
  );
});

test("Owner: valid Kotlin create & partial update on watchProgress succeed; rejects ghost fields & immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("154587").set({
      userId: ALICE_UID,
      animeId: 154587,
      title: "Frieren: Beyond Journey's End",
      coverUrl: "https://example.com/frieren.jpg",
      episodeNumber: 1,
      totalEpisodes: 28,
      positionMs: 120000,
      durationMs: 1440000,
      watchedEpisodes: [1],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("154587").update({
      episodeNumber: 2,
      positionMs: 45000,
      durationMs: 1440000,
      watchedEpisodes: [1, 2],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").get()
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("154587").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId `id` field or ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("999").set({
      id: "999",
      userId: ALICE_UID,
      animeId: 999,
      title: "Ghost",
      coverUrl: "",
      episodeNumber: 1,
      totalEpisodes: 12,
      positionMs: 0,
      durationMs: 0,
      watchedEpisodes: [1],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("555").set({
      userId: ALICE_UID,
      animeId: 555,
      title: "Future",
      coverUrl: "",
      bannerUrl: "",
      score: 80,
      totalEpisodes: 12,
      year: 2025,
      genres: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const aliceDb = context.firestore();
    const created = new Date(Date.now() - 10000);
    await aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("21").set({
      userId: ALICE_UID,
      animeId: 21,
      title: "One Piece",
      coverUrl: "",
      bannerUrl: "",
      score: 88,
      totalEpisodes: 1100,
      year: 1999,
      genres: ["Action"],
      createdAt: created,
      updatedAt: created,
    });
    await aliceDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("21").set({
      userId: ALICE_UID,
      animeId: 21,
      title: "One Piece",
      coverUrl: "",
      episodeNumber: 1,
      totalEpisodes: 1100,
      positionMs: 1000,
      durationMs: 1440000,
      watchedEpisodes: [1],
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("21").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("21").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchProgress").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchProgress").doc("21").update({
      episodeNumber: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("22").set({
      userId: ALICE_UID,
      animeId: 22,
      title: "Spoof",
      coverUrl: "",
      bannerUrl: "",
      score: 50,
      totalEpisodes: 12,
      year: 2020,
      genres: [],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
