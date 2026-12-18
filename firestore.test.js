const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sumbal_1";
const BOB_UID = "bob_sumbal_2";
const CHARLIE_UID = "charlie_sumbal_3";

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

function buildProfilePayload(uid, pastDate) {
  return {
    userId: uid,
    callsign: "SumbalRanger",
    playerTag: "SBR-1024",
    level: 1,
    xp: 0,
    rankPoints: 1000,
    rankTier: "Bronze I",
    kills: 0,
    wins: 0,
    matchesPlayed: 0,
    characterSkin: "ZAIN_STRIKER",
    weaponSkin: "CHINAR_GOLD",
    achievements: ["FIRST_DROP"],
    createdAt: pastDate,
    updatedAt: pastDate,
  };
}

function buildRoomPayload(hostUid, roomCode, pastDate) {
  return {
    hostUid,
    roomCode,
    mode: "BR_SOLO",
    status: "LOBBY",
    maxPlayers: 30,
    fillWithBots: true,
    memberUids: [hostUid],
    zoneRadius: 980.0,
    zoneCenterX: 0.0,
    zoneCenterZ: 0.0,
    createdAt: pastDate,
    updatedAt: pastDate,
  };
}

function buildParticipantPayload(uid, pastDate) {
  return {
    userId: uid,
    callsign: "SumbalRanger",
    teamId: 1,
    posX: 0.0,
    posY: 2.0,
    posZ: 0.0,
    yaw: 0.0,
    hp: 100,
    alive: true,
    kills: 0,
    ready: true,
    updatedAt: pastDate,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("players").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("players").doc(ALICE_UID).set(buildProfilePayload(ALICE_UID, past))
  );
  await assertFails(unauthDb.collection("rooms").doc("room_ABC123").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("matchHistory").get()
  );
});

test("Player profile: owner create, partial update, immutable guards, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create aligned with CloudRepository.ensurePlayerProfile
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).set(buildProfilePayload(ALICE_UID, created))
  );

  // Partial update aligned with CloudRepository.updateLoadoutSkins
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).update({
      callsign: "ChinarSniper",
      characterSkin: "MEHR_SHADOW",
      weaponSkin: "JHELUM_COBALT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update aligned with CloudRepository.recordMatchAndProgress
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).update({
      level: 2,
      xp: 620,
      rankPoints: 1035,
      rankTier: "Bronze I",
      kills: 4,
      wins: 1,
      matchesPlayed: 1,
      achievements: ["FIRST_DROP", "SUMBAL_CHAMPION"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt cannot be modified
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("players").doc(BOB_UID).set(
      buildProfilePayload(BOB_UID, new Date(Date.now() + 60000))
    )
  );

  // Bob can read Alice's public player card (used when adding friend by UID), cannot update it or list all players
  await assertSucceeds(bobDb.collection("players").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("players").doc(ALICE_UID).update({ kills: 999 }));
  await assertFails(bobDb.collection("players").get());
});

test("User-scoped matchHistory and friends subcollections enforce strict ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_1").set({
      userId: ALICE_UID,
      mode: "BR_SOLO",
      placement: 1,
      kills: 6,
      damage: 840,
      survivalSeconds: 420,
      xpEarned: 520,
      won: true,
      createdAt: past,
    })
  );

  // Match history is immutable (allow update: if false)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_1").update({
      kills: 20,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("matchHistory").get()
  );

  // Friends subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      userId: ALICE_UID,
      friendUid: BOB_UID,
      friendCallsign: "BobSniper",
      friendTag: "SBR-2048",
      friendRank: "Silver I",
      status: "FRIEND",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("friends").get()
  );
});

test("Multiplayer rooms and participants support host start, member join, and pose sync", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const roomId = "room_SUMB99";

  // Host creates room + initial participant doc
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).set(buildRoomPayload(ALICE_UID, "SUMB99", created))
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("participants").doc(ALICE_UID)
      .set(buildParticipantPayload(ALICE_UID, created))
  );

  // Bob joins LOBBY by appending UID to memberUids and creating own participant doc
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("participants").doc(BOB_UID)
      .set(buildParticipantPayload(BOB_UID, new Date(Date.now() - 2500)))
  );

  // Scoped room query (CloudRepository.observeMyRooms) succeeds; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("rooms").get());

  // Bob cannot hijack host status transitions
  await assertFails(
    bobDb.collection("rooms").doc(roomId).update({
      status: "IN_GAME",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Host starts match
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).update({
      status: "IN_GAME",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Bob syncs live pose using set() (mirrors CloudRepository.writeParticipantState)
  const bobPoseUpdate = buildParticipantPayload(BOB_UID, new Date(Date.now() - 1000));
  bobPoseUpdate.posX = 125.5;
  bobPoseUpdate.posZ = -44.2;
  bobPoseUpdate.yaw = 90.0;
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomId).collection("participants").doc(BOB_UID).set(bobPoseUpdate)
  );

  // Room member Alice can read Bob's participant doc; non-member Charlie cannot
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomId).collection("participants").doc(BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("rooms").doc(roomId).collection("participants").doc(BOB_UID).get()
  );
});
