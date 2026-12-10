const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const ADMIN_UID = "admin_uid_999";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserProfile(uid, extra = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Alice Scholar",
    email: "alice@example.com",
    role: "student",
    accountStatus: "active",
    dailyGoalMinutes: 60,
    totalStudyMinutes: 0,
    completedTasksCount: 0,
    currentStreak: 0,
    xp: 0,
    level: 1,
    quizzesCompleted: 0,
    notesCount: 0,
    pomodoroSessions: 0,
    aiQueriesUsed: 0,
    claimedChallenges: [],
    createdAt: now,
    updatedAt: now,
    ...extra,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any StudyVerse collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("leaderboard").get());
  await assertFails(unauth.collection("platformConfig").doc("global").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );
});

test("User profile: owner create & partial update succeed; role escalation & cross-user read fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Owner cannot self-assign admin role on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validUserProfile(ALICE_UID, { role: "admin" }))
  );

  // Valid create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoalMinutes: 90,
      xp: 120,
      level: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner cannot escalate role on update or inject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user read & list fail (PII protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Smart notes, subjects, studyTasks, studySessions, quizResults, and documents: owner CRUD succeeds and cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = new Date(Date.now() - 3000);

  // Notes
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notes")
      .doc("note_1")
      .set({
        userId: ALICE_UID,
        title: "Quantum Mechanics",
        content: "Wave-particle duality notes",
        subjectName: "Physics",
        pinned: true,
        tags: ["physics", "exam"],
        createdAt: t,
        updatedAt: t,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notes")
      .doc("note_1")
      .update({
        title: "Quantum Mechanics II",
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  // Reject @DocumentId `id` inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notes")
      .doc("note_2")
      .set({
        id: "note_2",
        userId: ALICE_UID,
        title: "Bad Note",
        content: "Contains id",
        subjectName: "Physics",
        pinned: false,
        tags: [],
        createdAt: t,
        updatedAt: t,
      })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notes").get()
  );

  // Subjects
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subjects")
      .doc("sub_1")
      .set({
        userId: ALICE_UID,
        name: "Mathematics",
        colorHex: "#4F46E5",
        targetHours: 20,
        createdAt: t,
        updatedAt: t,
      })
  );

  // Study Tasks
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studyTasks")
      .doc("task_1")
      .set({
        userId: ALICE_UID,
        title: "Calculus Revision",
        subjectName: "Mathematics",
        scheduledDate: "2026-12-10",
        timeSlot: "05:00 PM",
        durationMinutes: 45,
        taskType: "REVISION",
        priority: "HIGH",
        completed: false,
        createdAt: t,
        updatedAt: t,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studyTasks")
      .doc("task_1")
      .update({
        completed: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Study Sessions (immutable after create)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studySessions")
      .doc("sess_1")
      .set({
        userId: ALICE_UID,
        subjectName: "Mathematics",
        durationMinutes: 25,
        sessionType: "FOCUS",
        xpEarned: 50,
        dateKey: "2026-12-10",
        createdAt: t,
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studySessions")
      .doc("sess_1")
      .update({ xpEarned: 999 })
  );

  // Quiz Results
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("quizResults")
      .doc("quiz_1")
      .set({
        userId: ALICE_UID,
        topic: "Linear Algebra",
        subjectName: "Mathematics",
        difficulty: "MEDIUM",
        totalQuestions: 5,
        correctAnswers: 4,
        scorePercent: 80,
        durationSeconds: 120,
        xpEarned: 90,
        createdAt: t,
      })
  );

  // Documents
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("documents")
      .doc("doc_1")
      .set({
        userId: ALICE_UID,
        title: "Lecture 1 Slides",
        subjectName: "Physics",
        fileName: "lecture1.pdf",
        mimeType: "application/pdf",
        sizeBytes: 204800,
        localPath: "/data/user/0/app/files/study_docs/lecture1.pdf",
        createdAt: t,
        updatedAt: t,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("documents")
      .doc("doc_1")
      .update({
        aiSummary: "Summary of lecture 1",
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("Leaderboard allows signed-in reads and owner-only writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      xp: 250,
      level: 2,
      currentStreak: 3,
      totalStudyMinutes: 120,
      updatedAt: t,
    })
  );

  await assertSucceeds(bobDb.collection("leaderboard").get());
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({ xp: 9999, updatedAt: t })
  );
});

test("Admin RBAC: email spoofing rejected, verified admin or admins doc succeeds", async () => {
  const spoofedDb = testEnv
    .authenticatedContext("spoof_1", {
      email: "tishikarana250@gmail.com",
      email_verified: false,
    })
    .firestore();
  const studentDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "tishikarana250@gmail.com",
      email_verified: true,
    })
    .firestore();
  const t = new Date(Date.now() - 1000);

  const configPayload = {
    dailyAiLimit: 75,
    defaultDailyGoalMinutes: 60,
    announcementBanner: "Exam season sprint!",
    featuredSubjects: ["Mathematics", "Physics"],
    maintenanceMode: false,
    updatedBy: ADMIN_UID,
    updatedAt: t,
  };

  await assertFails(
    spoofedDb.collection("platformConfig").doc("global").set(configPayload)
  );
  await assertFails(
    studentDb.collection("platformConfig").doc("global").set(configPayload)
  );
  await assertSucceeds(
    verifiedAdminDb.collection("platformConfig").doc("global").set(configPayload)
  );
  await assertSucceeds(
    studentDb.collection("platformConfig").doc("global").get()
  );
  await assertSucceeds(verifiedAdminDb.collection("users").get());
});
