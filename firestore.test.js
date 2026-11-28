const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";
const ROOM_CODE = "K7M9P2";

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

function createRoomPayload(uid, nickname, ts) {
  return {
    roomCode: ROOM_CODE,
    creatorUid: uid,
    memberUids: [uid],
    members: {
      [uid]: {
        uid,
        nickname,
        avatarColorIndex: 0,
        lastWakeDate: "",
      },
    },
    totalExp: 0,
    streak: 0,
    lastBothDate: "",
    journalEntries: [],
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user cannot read, list, or write rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauthDb.collection("rooms").get());
  await assertFails(
    unauthDb.collection("rooms").doc(ROOM_CODE).set(createRoomPayload(ALICE_UID, "Rani", ts))
  );
});

test("Room lifecycle with shared journal entries and 2-member isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const created = new Date(Date.now() - 10000);

  await assertSucceeds(aliceDb.collection("rooms").doc(ROOM_CODE).get());
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(createRoomPayload(ALICE_UID, "Rani", created))
  );

  // Bob joins open 1-member room
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).get());
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`members.${BOB_UID}`]: {
        uid: BOB_UID,
        nickname: "Bima",
        avatarColorIndex: 1,
        lastWakeDate: "",
      },
      updatedAt: new Date(Date.now() - 5000),
    })
  );

  // Non-member Charlie is blocked
  await assertFails(charlieDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(charlieDb.collection("rooms").get());

  // Filtered query succeeds; unfiltered fails
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("rooms").get());

  // Alice presses Aku Bangun with a <=100 char journal entry (+1 EXP)
  const aliceEntry = {
    uid: ALICE_UID,
    nickname: "Rani",
    message: "Selamat pagi sayang, kopinya udah siap!",
    date: "2026-11-26",
    avatarColorIndex: 0,
  };
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      [`members.${ALICE_UID}.lastWakeDate`]: "2026-11-26",
      totalExp: 1,
      journalEntries: [aliceEntry],
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Reject oversized (>100 chars) journal entry from Bob
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      [`members.${BOB_UID}.lastWakeDate`]: "2026-11-26",
      totalExp: 3,
      streak: 1,
      lastBothDate: "2026-11-26",
      journalEntries: [
        aliceEntry,
        {
          uid: BOB_UID,
          nickname: "Bima",
          message: "x".repeat(101),
          date: "2026-11-26",
          avatarColorIndex: 1,
        },
      ],
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Bob presses Aku Bangun with valid journal entry (+1 EXP +1 bonus = +2 EXP, streak = 1)
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      [`members.${BOB_UID}.lastWakeDate`]: "2026-11-26",
      totalExp: 3,
      streak: 1,
      lastBothDate: "2026-11-26",
      journalEntries: [
        aliceEntry,
        {
          uid: BOB_UID,
          nickname: "Bima",
          message: "Pagi! Semangat hari ini 🌱",
          date: "2026-11-26",
          avatarColorIndex: 1,
        },
      ],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Nickname update without altering journalEntries or EXP succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      [`members.${ALICE_UID}.nickname`]: "Rani Pagi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
