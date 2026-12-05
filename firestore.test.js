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

function createMessagePayload(uid, nickname, avatarColorIndex, text, ts) {
  return {
    roomCode: ROOM_CODE,
    senderUid: uid,
    senderNickname: nickname,
    senderAvatarColorIndex: avatarColorIndex,
    text,
    reactions: {},
    readBy: [uid],
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Couple chat messages: strict room-member isolation, validation, read receipts, and reactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(createRoomPayload(ALICE_UID, "Rani", created))
  );

  // Non-member Charlie cannot read or write messages even while room has 1 member
  await assertFails(charlieDb.collection("rooms").doc(ROOM_CODE).collection("messages").get());
  await assertFails(
    charlieDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("msg_charlie")
      .set(createMessagePayload(CHARLIE_UID, "Charlie", 2, "Halo?", created))
  );

  // Unauthenticated access is blocked
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).collection("messages").get());

  // Bob joins room
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`members.${BOB_UID}`]: {
        uid: BOB_UID,
        nickname: "Bima",
        avatarColorIndex: 1,
        lastWakeDate: "",
      },
      updatedAt: new Date(Date.now() - 8000),
    })
  );

  const msgRefAlice = aliceDb.collection("rooms").doc(ROOM_CODE).collection("messages").doc("msg_1");
  const msgRefBob = bobDb.collection("rooms").doc(ROOM_CODE).collection("messages").doc("msg_1");
  const msgTime = new Date(Date.now() - 5000);

  // Invalid message creations fail (empty text, >500 chars, spoofed sender, future timestamp)
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("bad_empty")
      .set(createMessagePayload(ALICE_UID, "Rani", 0, "", msgTime))
  );
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("bad_long")
      .set(createMessagePayload(ALICE_UID, "Rani", 0, "a".repeat(501), msgTime))
  );
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("bad_spoof")
      .set(createMessagePayload(BOB_UID, "Bima", 1, "Spoof!", msgTime))
  );
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("bad_future")
      .set(createMessagePayload(ALICE_UID, "Rani", 0, "Masa depan", new Date(Date.now() + 60000)))
  );

  // Alice sends valid message
  await assertSucceeds(
    msgRefAlice.set(createMessagePayload(ALICE_UID, "Rani", 0, "Selamat pagi sayang 🌱", msgTime))
  );

  // Bob lists chat history ordered by createdAt desc
  await assertSucceeds(
    bobDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get()
  );

  // Bob marks Alice's message as read
  await assertSucceeds(
    msgRefBob.update({
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Bob cannot drop Alice from readBy or edit message text
  await assertFails(
    msgRefBob.update({
      readBy: [BOB_UID],
      updatedAt: new Date(Date.now() - 3500),
    })
  );
  await assertFails(
    msgRefBob.update({
      text: "Diubah diam-diam",
      updatedAt: new Date(Date.now() - 3500),
    })
  );

  // Bob reacts with allowed emoji; invalid emoji fails
  await assertSucceeds(
    msgRefBob.update({
      [`reactions.${BOB_UID}`]: "❤️",
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertFails(
    msgRefBob.update({
      [`reactions.${BOB_UID}`]: "💀",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Alice adds her reaction without disturbing Bob's reaction
  await assertSucceeds(
    msgRefAlice.update({
      [`reactions.${ALICE_UID}`]: "🌸",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice cannot overwrite Bob's reaction
  await assertFails(
    msgRefAlice.update({
      [`reactions.${BOB_UID}`]: "☀️",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Alice removes her own reaction
  await assertSucceeds(
    msgRefAlice.update({
      reactions: { [BOB_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 1200),
    })
  );

  // When Alice leaves the 2-member room, she immediately loses message access
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [BOB_UID],
      members: {
        [BOB_UID]: {
          uid: BOB_UID,
          nickname: "Bima",
          avatarColorIndex: 1,
          lastWakeDate: "",
        },
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("rooms").doc(ROOM_CODE).collection("messages").get());
});

function createLocationPayload(
  db,
  uid,
  lat,
  lng,
  accuracyM = 18.5,
  precision = "exact",
  telemetry = { batteryLevel: 86, batteryCharging: true, deviceName: "Samsung Galaxy S25" }
) {
  return {
    uid,
    lat,
    lng,
    accuracyM,
    precision,
    ...telemetry,
    updatedAt: db.app.firebase.firestore.FieldValue.serverTimestamp(),
  };
}

test("Location sharing: member write/read, non-member denied, no cross-user write, range checks, owner delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(createRoomPayload(ALICE_UID, "Rani", created))
  );

  const aliceLocAsAlice = aliceDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(ALICE_UID);
  const aliceLocAsBob = bobDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(ALICE_UID);
  const bobLocAsAlice = aliceDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(BOB_UID);
  const bobLocAsBob = bobDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(BOB_UID);
  const charlieLocAsCharlie = charlieDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(CHARLIE_UID);
  const charlieLocations = charlieDb.collection("rooms").doc(ROOM_CODE).collection("locations");

  // 0. Solo (1-member) room cannot write or read/list locations
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2088, 106.8456, 15.0, "exact"))
  );
  await assertFails(aliceLocAsAlice.get());
  await assertFails(aliceDb.collection("rooms").doc(ROOM_CODE).collection("locations").get());

  // Bob joins -> now a 2-member room
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      [`members.${BOB_UID}`]: {
        uid: BOB_UID,
        nickname: "Bima",
        avatarColorIndex: 1,
        lastWakeDate: "",
      },
      updatedAt: new Date(Date.now() - 8000),
    })
  );

  // 1. Member can create/update own location and read partner's location in a 2-member room
  await assertSucceeds(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2088, 106.8456, 15.0, "exact"))
  );
  await assertSucceeds(aliceLocAsBob.get());
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).collection("locations").get());

  await assertSucceeds(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.21, 106.847, 500, "approx"))
  );
  await assertSucceeds(
    bobLocAsBob.set(createLocationPayload(bobDb, BOB_UID, -6.9175, 107.6191, 22, "exact"))
  );
  await assertSucceeds(bobLocAsAlice.get());

  // 2. Unauthenticated & non-member Charlie are denied read, list, write, delete
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(ALICE_UID).get());
  await assertFails(charlieLocations.doc(ALICE_UID).get());
  await assertFails(charlieLocations.get());
  await assertFails(
    charlieLocAsCharlie.set(createLocationPayload(charlieDb, CHARLIE_UID, -6.2, 106.8, 10, "exact"))
  );
  await assertFails(charlieLocations.doc(ALICE_UID).delete());

  // 3. Writing someone else's document or spoofing uid field is denied
  await assertFails(
    bobLocAsAlice.set(createLocationPayload(aliceDb, BOB_UID, -6.2, 106.8, 10, "exact"))
  );
  await assertFails(
    bobLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, BOB_UID, -6.2, 106.8, 10, "exact"))
  );

  // 4. Out-of-range coordinates, invalid accuracy, invalid precision, extra keys, and client timestamp denied
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -90.1, 106.8, 10, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, 90.01, 106.8, 10, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, -180.5, 10, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 180.1, 10, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, -1, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 5001, "exact"))
  );
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "city"))
  );
  await assertFails(
    aliceLocAsAlice.set({
      ...createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact"),
      history: [],
    })
  );
  await assertFails(
    aliceLocAsAlice.set({
      uid: ALICE_UID,
      lat: -6.2,
      lng: 106.8,
      accuracyM: 10,
      precision: "exact",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Out-of-range battery, non-boolean charging, oversized deviceName denied; 6-key legacy payload allowed
  await assertFails(
    aliceLocAsAlice.set(
      createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact", {
        batteryLevel: 101,
        batteryCharging: false,
        deviceName: "Pixel 8",
      })
    )
  );
  await assertFails(
    aliceLocAsAlice.set(
      createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact", {
        batteryLevel: -2,
        batteryCharging: false,
        deviceName: "Pixel 8",
      })
    )
  );
  await assertFails(
    aliceLocAsAlice.set(
      createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact", {
        batteryLevel: 75,
        batteryCharging: "yes",
        deviceName: "Pixel 8",
      })
    )
  );
  await assertFails(
    aliceLocAsAlice.set(
      createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact", {
        batteryLevel: 75,
        batteryCharging: false,
        deviceName: "x".repeat(49),
      })
    )
  );
  await assertSucceeds(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 10, "exact", {}))
  );

  // 5. Partner cannot delete owner's document, but owner can delete own document
  await assertFails(aliceLocAsBob.delete());
  await assertSucceeds(aliceLocAsAlice.delete());

  // 6. Partner swap scenario: Bob leaves (back to 1-member room), then Charlie joins
  await assertSucceeds(bobLocAsBob.delete());
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID],
      members: {
        [ALICE_UID]: {
          uid: ALICE_UID,
          nickname: "Rani",
          avatarColorIndex: 0,
          lastWakeDate: "",
        },
      },
      updatedAt: new Date(Date.now() - 6000),
    })
  );

  // Solo Alice cannot write or read while partner is absent
  await assertFails(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.2, 106.8, 15, "exact"))
  );
  await assertFails(aliceLocAsAlice.get());
  await assertFails(bobLocAsBob.get());

  // Charlie joins as the new 2nd member
  await assertSucceeds(
    charlieDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      [`members.${CHARLIE_UID}`]: {
        uid: CHARLIE_UID,
        nickname: "Citra",
        avatarColorIndex: 1,
        lastWakeDate: "",
      },
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Alice and Charlie can write/read; former partner Bob remains denied
  await assertSucceeds(
    aliceLocAsAlice.set(createLocationPayload(aliceDb, ALICE_UID, -6.21, 106.85, 15, "exact"))
  );
  await assertSucceeds(
    charlieLocAsCharlie.set(createLocationPayload(charlieDb, CHARLIE_UID, -6.22, 106.86, 20, "exact"))
  );
  await assertSucceeds(charlieLocations.doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(CHARLIE_UID).get());
  await assertFails(bobDb.collection("rooms").doc(ROOM_CODE).collection("locations").doc(ALICE_UID).get());
});

