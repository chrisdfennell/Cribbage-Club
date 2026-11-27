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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function makeRoundState(overrides = {}) {
  return {
    roundNumber: 1,
    dealerSeat: 0,
    activeTurnSeat: 1,
    hostHand: [],
    guestHand: [],
    hostPlayedCards: [],
    guestPlayedCards: [],
    cribCards: [],
    hostDiscarded: false,
    guestDiscarded: false,
    starterCard: "",
    peggingPile: [],
    peggingCount: 0,
    peggingHistory: [],
    hostSaidGo: false,
    guestSaidGo: false,
    lastPlaySeat: -1,
    hostAckShow: false,
    guestAckShow: false,
    ...overrides,
  };
}

function makeRoomCreatePayload(roomCode, hostUid, hostName, created) {
  return {
    roomCode,
    hostUid,
    hostName,
    guestUid: "",
    guestName: "",
    memberUids: [hostUid],
    status: "WAITING",
    targetScore: 121,
    hostScore: 0,
    hostBackPeg: 0,
    guestScore: 0,
    guestBackPeg: 0,
    winnerSeat: -1,
    lastActionSummary: `${hostName} opened table ${roomCode}`,
    stateVersion: 0,
    round: makeRoundState(),
    createdAt: created,
    updatedAt: created,
  };
}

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

test("Unauthenticated user cannot read or write users, matchHistory, or rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastTime();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      gamesPlayed: 0,
      gamesWon: 0,
      skunksGiven: 0,
      highestHandScore: 0,
      totalPointsPegged: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(unauthDb.collection("rooms").where("status", "==", "WAITING").get());
  await assertFails(
    unauthDb.collection("rooms").doc("CRIB42").set(makeRoomCreatePayload("CRIB42", ALICE_UID, "Alice", ts))
  );
});

test("User profile: owner create, partial update, bounds, ghost fields, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      gamesPlayed: 0,
      gamesWon: 0,
      skunksGiven: 0,
      highestHandScore: 0,
      totalPointsPegged: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gamesPlayed: 1,
      gamesWon: 1,
      highestHandScore: 24,
      totalPointsPegged: 121,
      updatedAt: pastTime(1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highestHandScore: 30,
      updatedAt: pastTime(500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "FutureClock",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTime(500),
    })
  );
});

test("Match history subcollection: owner CRUD & list succeed; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_001").set({
      opponentName: "Bob",
      matchMode: "MULTIPLAYER_CLOUD",
      myScore: 121,
      opponentScore: 88,
      won: true,
      skunk: true,
      highestHand: 16,
      roomCode: "CRIB42",
      createdAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_001").update({
      myScore: 120,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("matchHistory").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_001").get()
  );
});

test("Rooms lifecycle: create, list, join, move, abandon, terminal lock, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastTime(15000);

  // 1. Create room CRIB42
  await assertSucceeds(
    aliceDb.collection("rooms").doc("CRIB42").set(
      makeRoomCreatePayload("CRIB42", ALICE_UID, "Alice", created)
    )
  );

  // Reject create with @DocumentId "id" field
  const badPayload = makeRoomCreatePayload("CRIB99", ALICE_UID, "Alice", created);
  badPayload.id = "CRIB99";
  await assertFails(aliceDb.collection("rooms").doc("CRIB99").set(badPayload));

  // 2. Scoped list queries succeed; unfiltered list fails
  await assertSucceeds(
    bobDb.collection("rooms").where("status", "==", "WAITING").get()
  );
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("rooms").get());

  // 3. Host cannot join own room
  await assertFails(
    aliceDb.collection("rooms").doc("CRIB42").update({
      guestUid: ALICE_UID,
      guestName: "Alice",
      memberUids: [ALICE_UID, ALICE_UID],
      status: "DISCARD",
      stateVersion: 1,
      updatedAt: pastTime(10000),
    })
  );

  // 4. Bob joins room CRIB42 and deals initial 6 cards each
  const dealtRound = makeRoundState({
    hostHand: ["5H", "5S", "5C", "JD", "KH", "2C"],
    guestHand: ["AS", "2D", "3H", "4C", "9S", "10D"],
  });
  await assertSucceeds(
    bobDb.collection("rooms").doc("CRIB42").update({
      guestUid: BOB_UID,
      guestName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      status: "DISCARD",
      round: dealtRound,
      lastActionSummary: "Bob joined! Discard 2 cards to the Crib.",
      stateVersion: 1,
      updatedAt: pastTime(8000),
    })
  );

  // 5. Charlie (non-member) cannot read or update active room
  await assertFails(charlieDb.collection("rooms").doc("CRIB42").get());
  await assertFails(
    charlieDb.collection("rooms").doc("CRIB42").update({
      status: "ABANDONED",
      lastActionSummary: "Hijacked",
      stateVersion: 2,
      updatedAt: pastTime(6000),
    })
  );

  // 6. StateVersion replay is rejected
  await assertFails(
    aliceDb.collection("rooms").doc("CRIB42").update({
      round: makeRoundState({
        hostHand: ["5H", "5S", "5C", "JD"],
        guestHand: ["AS", "2D", "3H", "4C", "9S", "10D"],
        cribCards: ["KH", "2C"],
        hostDiscarded: true,
      }),
      stateVersion: 1,
      updatedAt: pastTime(6000),
    })
  );

  // 7. Alice performs valid discard move (stateVersion -> 2)
  await assertSucceeds(
    aliceDb.collection("rooms").doc("CRIB42").update({
      round: makeRoundState({
        hostHand: ["5H", "5S", "5C", "JD"],
        guestHand: ["AS", "2D", "3H", "4C", "9S", "10D"],
        cribCards: ["KH", "2C"],
        hostDiscarded: true,
      }),
      lastActionSummary: "Alice discarded 2 cards to the Crib.",
      stateVersion: 2,
      updatedAt: pastTime(5000),
    })
  );

  // 8. Finish match (stateVersion -> 3)
  await assertSucceeds(
    bobDb.collection("rooms").doc("CRIB42").update({
      status: "FINISHED",
      hostScore: 121,
      hostBackPeg: 112,
      winnerSeat: 0,
      lastActionSummary: "Alice pegged out to 121!",
      stateVersion: 3,
      updatedAt: pastTime(2000),
    })
  );

  // 9. Terminal state lock: no further updates allowed after FINISHED
  await assertFails(
    aliceDb.collection("rooms").doc("CRIB42").update({
      hostScore: 100,
      stateVersion: 4,
      updatedAt: pastTime(500),
    })
  );

  // 10. Separate room: verify Abandon action succeeds and locks terminal state
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ABND01").set(
      makeRoomCreatePayload("ABND01", ALICE_UID, "Alice", created)
    )
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ABND01").update({
      status: "ABANDONED",
      lastActionSummary: "Alice left the table.",
      stateVersion: 1,
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("ABND01").update({
      status: "WAITING",
      lastActionSummary: "Reopen",
      stateVersion: 2,
      updatedAt: pastTime(500),
    })
  );
});
