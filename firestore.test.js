const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_racer_01";
const BOB_UID = "bob_racer_02";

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

function basePlayer(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "ApexDriver",
    credits: 12000,
    xp: 250,
    seasonPoints: 100,
    wins: 1,
    racesCompleted: 2,
    bestDriftScore: 4200,
    selectedCarId: "apex_gtr",
    ownedCarIds: ["apex_gtr"],
    equippedPaintHex: "#00E5FF",
    equippedAccentHex: "#FF9F0A",
    controlMode: "TOUCH",
    carUpgrades: { apex_gtr: "1,1,1,1,1" },
    careerStars: { canyon_1: 2 },
    claimedRewards: [],
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users are denied all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("players").doc(ALICE_UID).get());
  await assertFails(db.collection("leaderboard").where("visibility", "==", "PUBLIC").get());
  await assertFails(db.collection("multiplayer_rooms").where("visibility", "==", "PUBLIC").get());
});

test("Player profile enforces owner-only access and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("players").doc(ALICE_UID).set(basePlayer(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("players").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("players").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("players").doc(ALICE_UID).update({ credits: 999999 }));
  await assertFails(aliceDb.collection("players").get());

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).update({
      credits: 15000,
      xp: 450,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt tampering & ghost field
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      credits: 16000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Leaderboard enforces public query filter, owner writes, and immutable keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);
  const entryId = `${ALICE_UID}_red_mesa_QUICK_RACE`;

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(entryId).set({
      userId: ALICE_UID,
      driverName: "ApexDriver",
      carId: "apex_gtr",
      trackId: "red_mesa",
      mode: "QUICK_RACE",
      seasonId: "S1_2026",
      visibility: "PUBLIC",
      bestTimeMs: 74200,
      score: 8950,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("leaderboard")
      .where("visibility", "==", "PUBLIC")
      .where("seasonId", "==", "S1_2026")
      .get()
  );
  await assertFails(bobDb.collection("leaderboard").get());

  // Cross-user update denied
  await assertFails(
    bobDb.collection("leaderboard").doc(entryId).update({
      score: 99999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner update succeeds
  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(entryId).update({
      score: 9200,
      bestTimeMs: 73100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // @DocumentId `id` field must be rejected
  await assertFails(
    aliceDb.collection("leaderboard").doc("bad_entry").set({
      id: "bad_entry",
      userId: ALICE_UID,
      driverName: "ApexDriver",
      carId: "apex_gtr",
      trackId: "red_mesa",
      mode: "QUICK_RACE",
      seasonId: "S1_2026",
      visibility: "PUBLIC",
      bestTimeMs: 70000,
      score: 9000,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Tournaments allow public standing reads and owner-only score writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("tournaments").doc("tour_s1_canyon").collection("entries").doc(ALICE_UID).set({
      userId: ALICE_UID,
      tournamentId: "tour_s1_canyon",
      driverName: "ApexDriver",
      carId: "valkyrie_rs",
      visibility: "PUBLIC",
      score: 12400,
      bestTimeMs: 68500,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("tournaments").doc("tour_s1_canyon").collection("entries")
      .where("visibility", "==", "PUBLIC").get()
  );
  await assertFails(
    bobDb.collection("tournaments").doc("tour_s1_canyon").collection("entries").doc(ALICE_UID).update({
      score: 99999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Multiplayer rooms allow host create, member join, and per-racer telemetry sync", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const roomRef = aliceDb.collection("multiplayer_rooms").doc("room_apex_101");

  await assertSucceeds(
    roomRef.set({
      hostId: ALICE_UID,
      roomName: "Canyon Showdown",
      roomCode: "APEX42",
      trackId: "red_mesa",
      weather: "SUNNY",
      timeOfDay: "SUNSET",
      laps: 3,
      status: "WAITING",
      visibility: "PUBLIC",
      memberUids: [ALICE_UID],
      maxPlayers: 6,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob joins waiting room
  await assertSucceeds(
    bobDb.collection("multiplayer_rooms").doc("room_apex_101").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Racer telemetry creation requires existing room and owner uid
  await assertSucceeds(
    bobDb.collection("multiplayer_rooms").doc("room_apex_101").collection("racers").doc(BOB_UID).set({
      userId: BOB_UID,
      driverName: "BobDrift",
      carId: "kuro_shiden",
      paintHex: "#FF9F0A",
      visibility: "PUBLIC",
      trackProgress: 0.42,
      lateralOffset: -0.5,
      lap: 1,
      speedKmh: 248,
      finished: false,
      finishTimeMs: 0,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Alice cannot spoof Bob's telemetry
  await assertFails(
    aliceDb.collection("multiplayer_rooms").doc("room_apex_101").collection("racers").doc(BOB_UID).update({
      speedKmh: 10,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Filtered lobby query succeeds
  await assertSucceeds(
    bobDb.collection("multiplayer_rooms").where("visibility", "==", "PUBLIC").get()
  );
  // Unfiltered lobby query fails
  await assertFails(bobDb.collection("multiplayer_rooms").get());
});
