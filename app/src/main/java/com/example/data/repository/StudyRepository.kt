package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.LeaderboardEntry
import com.example.data.model.PlatformConfig
import com.example.data.model.QuizDifficulty
import com.example.data.model.QuizResult
import com.example.data.model.SessionType
import com.example.data.model.SmartNote
import com.example.data.model.StudyDocument
import com.example.data.model.StudySession
import com.example.data.model.StudyTask
import com.example.data.model.Subject
import com.example.data.model.TaskPriority
import com.example.data.model.TaskType
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> safeCollectionFlow(
        path: String,
        query: Query,
        uid: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "User ID mismatch." }
            val userRef = db.collection("users").document(uid)
            val existing = userRef.get().await()
            val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "StudyVerse Scholar").take(80)
            val safeEmail = user.email?.take(160)
            val safePhoto = user.photoUrl?.toString()?.take(500)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "role" to "student",
                    "accountStatus" to "active",
                    "dailyGoalMinutes" to 60L,
                    "totalStudyMinutes" to 0L,
                    "completedTasksCount" to 0L,
                    "currentStreak" to 0L,
                    "xp" to 0L,
                    "level" to 1L,
                    "quizzesCompleted" to 0L,
                    "notesCount" to 0L,
                    "pomodoroSessions" to 0L,
                    "aiQueriesUsed" to 0L,
                    "claimedChallenges" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()

                val lbPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "xp" to 0L,
                    "level" to 1L,
                    "currentStreak" to 0L,
                    "totalStudyMinutes" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection("leaderboard").document(uid).set(lbPayload).await()

                // Seed starter subjects once on account creation so new students can organize right away
                val starterSubjects = listOf(
                    Triple("Mathematics", "#4F46E5", 12L),
                    Triple("Computer Science", "#2563EB", 15L),
                    Triple("Physics", "#7C3AED", 10L)
                )
                for ((name, color, hours) in starterSubjects) {
                    val subRef = userRef.collection("subjects").document()
                    subRef.set(
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "colorHex" to color,
                            "targetHours" to hours,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else {
                // Keep display name / photo synced if updated on Google account
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updates["email"] = safeEmail
                if (safePhoto != null) updates["photoUrl"] = safePhoto
                userRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(userId: String): Boolean {
        val user = auth.currentUser ?: return false
        if (user.email == "tishikarana250@gmail.com" && user.isEmailVerified) return true
        return try {
            db.collection("admins").document(userId).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateDailyGoal(userId: String, minutes: Long): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Unauthorized profile write." }
            val bounded = minutes.coerceIn(10L, 720L)
            db.collection("users").document(uid).update(
                mapOf(
                    "dailyGoalMinutes" to bounded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementAiQueries(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val currentXp = snap.getLong("xp") ?: 0L
            val newXp = currentXp + 5L
            val newLevel = 1L + (newXp / 250L)
            userRef.update(
                mapOf(
                    "aiQueriesUsed" to FieldValue.increment(1L),
                    "xp" to newXp,
                    "level" to newLevel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncLeaderboard(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimDailyChallenge(userId: String, challengeKey: String, rewardXp: Long): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val profile = snap.toObject(UserProfile::class.java) ?: return Result.failure(IllegalStateException("Profile missing"))
            if (challengeKey in profile.claimedChallenges) {
                return Result.success(Unit)
            }
            val updatedChallenges = (profile.claimedChallenges + challengeKey).takeLast(20)
            val newXp = profile.xp + rewardXp.coerceIn(10L, 500L)
            val newLevel = 1L + (newXp / 250L)
            userRef.update(
                mapOf(
                    "claimedChallenges" to updatedChallenges,
                    "xp" to newXp,
                    "level" to newLevel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncLeaderboard(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncLeaderboard(uid: String) {
        try {
            val snap = db.collection("users").document(uid).get().await()
            val profile = snap.toObject(UserProfile::class.java) ?: return
            val lbRef = db.collection("leaderboard").document(uid)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to profile.displayName.take(80),
                "photoUrl" to profile.photoUrl?.take(500),
                "xp" to profile.xp,
                "level" to profile.level,
                "currentStreak" to profile.currentStreak,
                "totalStudyMinutes" to profile.totalStudyMinutes,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            lbRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "leaderboard/$uid")
        }
    }

    // --- Smart Notes ---
    fun observeNotes(userId: String): Flow<List<SmartNote>> =
        safeCollectionFlow(
            path = "users/$userId/notes",
            query = db.collection("users").document(userId).collection("notes"),
            uid = userId,
            clazz = SmartNote::class.java
        )

    suspend fun saveNote(
        userId: String,
        noteId: String?,
        title: String,
        content: String,
        subjectName: String,
        pinned: Boolean,
        tags: List<String>
    ): Result<String> {
        val cleanTitle = title.trim().ifBlank { "Untitled Note" }.take(200)
        val cleanContent = content.take(100000)
        val cleanSubject = subjectName.trim().ifBlank { "General" }.take(80)
        val cleanTags = tags.map { it.trim().take(30) }.filter { it.isNotBlank() }.distinct().take(10)
        var docPath = "users/$userId/notes"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val notesCol = db.collection("users").document(uid).collection("notes")
            if (noteId.isNullOrBlank()) {
                val docRef = notesCol.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "subjectName" to cleanSubject,
                        "pinned" to pinned,
                        "tags" to cleanTags,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val userRef = db.collection("users").document(uid)
                val snap = userRef.get().await()
                val newXp = (snap.getLong("xp") ?: 0L) + 15L
                userRef.update(
                    mapOf(
                        "notesCount" to FieldValue.increment(1L),
                        "xp" to newXp,
                        "level" to (1L + newXp / 250L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                syncLeaderboard(uid)
                Result.success(docRef.id)
            } else {
                val docRef = notesCol.document(noteId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "subjectName" to cleanSubject,
                        "pinned" to pinned,
                        "tags" to cleanTags,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(noteId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePinNote(userId: String, noteId: String, pinned: Boolean): Result<Unit> {
        val path = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("notes").document(noteId)
                .update(mapOf("pinned" to pinned, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        val path = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("notes").document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Subjects ---
    fun observeSubjects(userId: String): Flow<List<Subject>> =
        safeCollectionFlow(
            path = "users/$userId/subjects",
            query = db.collection("users").document(userId).collection("subjects"),
            uid = userId,
            clazz = Subject::class.java
        )

    suspend fun saveSubject(
        userId: String,
        name: String,
        colorHex: String,
        targetHours: Long,
        examDate: String?
    ): Result<Unit> {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotBlank()) { "Subject name cannot be empty." }
        val cleanColor = colorHex.trim().take(16).ifBlank { "#4F46E5" }
        val boundedHours = targetHours.coerceIn(1L, 2000L)
        val cleanExamDate = examDate?.trim()?.takeIf { it.isNotBlank() }?.take(20)
        val path = "users/$userId/subjects"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("subjects").document()
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "colorHex" to cleanColor,
                "targetHours" to boundedHours,
                "examDate" to cleanExamDate,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSubject(userId: String, subjectId: String): Result<Unit> {
        val path = "users/$userId/subjects/$subjectId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("subjects").document(subjectId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Study Planner Tasks ---
    fun observeStudyTasks(userId: String): Flow<List<StudyTask>> =
        safeCollectionFlow(
            path = "users/$userId/studyTasks",
            query = db.collection("users").document(userId).collection("studyTasks"),
            uid = userId,
            clazz = StudyTask::class.java
        )

    suspend fun saveStudyTask(
        userId: String,
        title: String,
        subjectName: String,
        scheduledDate: String,
        timeSlot: String,
        durationMinutes: Long,
        taskType: TaskType,
        priority: TaskPriority,
        notes: String?
    ): Result<Unit> {
        val cleanTitle = title.trim().take(200)
        require(cleanTitle.isNotBlank()) { "Task title cannot be empty." }
        val cleanSubject = subjectName.trim().ifBlank { "General" }.take(80)
        val cleanDate = scheduledDate.trim().ifBlank { todayDateKey() }.take(20)
        val cleanTime = timeSlot.trim().ifBlank { "09:00 AM" }.take(30)
        val boundedDuration = durationMinutes.coerceIn(5L, 720L)
        val cleanNotes = notes?.trim()?.takeIf { it.isNotBlank() }?.take(1000)
        val path = "users/$userId/studyTasks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("studyTasks").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "subjectName" to cleanSubject,
                "scheduledDate" to cleanDate,
                "timeSlot" to cleanTime,
                "durationMinutes" to boundedDuration,
                "taskType" to taskType.name,
                "priority" to priority.name,
                "completed" to false,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompletion(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        val path = "users/$userId/studyTasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val taskRef = db.collection("users").document(uid).collection("studyTasks").document(taskId)
            taskRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (completed) {
                val userRef = db.collection("users").document(uid)
                val snap = userRef.get().await()
                val newXp = (snap.getLong("xp") ?: 0L) + 25L
                userRef.update(
                    mapOf(
                        "completedTasksCount" to FieldValue.increment(1L),
                        "xp" to newXp,
                        "level" to (1L + newXp / 250L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                syncLeaderboard(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/studyTasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("studyTasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Pomodoro & Study Sessions ---
    fun observeStudySessions(userId: String): Flow<List<StudySession>> =
        safeCollectionFlow(
            path = "users/$userId/studySessions",
            query = db.collection("users").document(userId).collection("studySessions"),
            uid = userId,
            clazz = StudySession::class.java
        )

    suspend fun logStudySession(
        userId: String,
        subjectName: String,
        durationMinutes: Long,
        sessionType: SessionType
    ): Result<Long> {
        val cleanSubject = subjectName.trim().ifBlank { "General" }.take(80)
        val boundedDuration = durationMinutes.coerceIn(1L, 240L)
        val xpEarned = if (sessionType == SessionType.FOCUS) boundedDuration * 2L else 10L
        val today = todayDateKey()
        val path = "users/$userId/studySessions"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val sessionRef = db.collection("users").document(uid).collection("studySessions").document()
            sessionRef.set(
                mapOf(
                    "userId" to uid,
                    "subjectName" to cleanSubject,
                    "durationMinutes" to boundedDuration,
                    "sessionType" to sessionType.name,
                    "xpEarned" to xpEarned,
                    "dateKey" to today,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val profile = snap.toObject(UserProfile::class.java)
            val prevDate = profile?.lastStudyDate
            val newStreak = computeUpdatedStreak(prevDate, profile?.currentStreak ?: 0L, today)
            val newXp = (profile?.xp ?: 0L) + xpEarned
            val newLevel = 1L + (newXp / 250L)

            val updates = mutableMapOf<String, Any>(
                "xp" to newXp,
                "level" to newLevel,
                "currentStreak" to newStreak,
                "lastStudyDate" to today,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sessionType == SessionType.FOCUS) {
                updates["totalStudyMinutes"] = (profile?.totalStudyMinutes ?: 0L) + boundedDuration
                updates["pomodoroSessions"] = (profile?.pomodoroSessions ?: 0L) + 1L
            }
            userRef.update(updates).await()
            syncLeaderboard(uid)
            Result.success(xpEarned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Quiz Results ---
    fun observeQuizResults(userId: String): Flow<List<QuizResult>> =
        safeCollectionFlow(
            path = "users/$userId/quizResults",
            query = db.collection("users").document(userId).collection("quizResults"),
            uid = userId,
            clazz = QuizResult::class.java
        )

    suspend fun saveQuizResult(
        userId: String,
        topic: String,
        subjectName: String,
        difficulty: QuizDifficulty,
        totalQuestions: Int,
        correctAnswers: Int,
        durationSeconds: Int
    ): Result<Long> {
        val cleanTopic = topic.trim().ifBlank { "General Quiz" }.take(200)
        val cleanSubject = subjectName.trim().ifBlank { "General" }.take(80)
        val safeTotal = totalQuestions.coerceIn(1, 100)
        val safeCorrect = correctAnswers.coerceIn(0, safeTotal)
        val scorePercent = ((safeCorrect * 100.0) / safeTotal).toInt().coerceIn(0, 100)
        val xpEarned = (safeCorrect * 15L + if (scorePercent >= 80) 30L else 10L)
        val path = "users/$userId/quizResults"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("quizResults").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "topic" to cleanTopic,
                    "subjectName" to cleanSubject,
                    "difficulty" to difficulty.name,
                    "totalQuestions" to safeTotal.toLong(),
                    "correctAnswers" to safeCorrect.toLong(),
                    "scorePercent" to scorePercent.toLong(),
                    "durationSeconds" to durationSeconds.coerceIn(0, 86400).toLong(),
                    "xpEarned" to xpEarned,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val profile = snap.toObject(UserProfile::class.java)
            val today = todayDateKey()
            val newStreak = computeUpdatedStreak(profile?.lastStudyDate, profile?.currentStreak ?: 0L, today)
            val newXp = (profile?.xp ?: 0L) + xpEarned
            userRef.update(
                mapOf(
                    "quizzesCompleted" to FieldValue.increment(1L),
                    "xp" to newXp,
                    "level" to (1L + newXp / 250L),
                    "currentStreak" to newStreak,
                    "lastStudyDate" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncLeaderboard(uid)
            Result.success(xpEarned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Study Documents ---
    fun observeDocuments(userId: String): Flow<List<StudyDocument>> =
        safeCollectionFlow(
            path = "users/$userId/documents",
            query = db.collection("users").document(userId).collection("documents"),
            uid = userId,
            clazz = StudyDocument::class.java
        )

    suspend fun saveDocumentMetadata(
        userId: String,
        title: String,
        subjectName: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        localPath: String
    ): Result<String> {
        val path = "users/$userId/documents"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid).collection("documents").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { fileName }.take(200),
                    "subjectName" to subjectName.trim().ifBlank { "General" }.take(80),
                    "fileName" to fileName.take(255),
                    "mimeType" to mimeType.take(120),
                    "sizeBytes" to sizeBytes.coerceIn(0L, 104857600L),
                    "localPath" to localPath.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDocumentSummary(userId: String, docId: String, summary: String): Result<Unit> {
        val path = "users/$userId/documents/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("documents").document(docId)
                .update(
                    mapOf(
                        "aiSummary" to summary.take(20000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(userId: String, docId: String): Result<Unit> {
        val path = "users/$userId/documents/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("documents").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Leaderboard & Platform Config ---
    fun observeLeaderboard(userId: String): Flow<List<LeaderboardEntry>> =
        safeCollectionFlow(
            path = "leaderboard",
            query = db.collection("leaderboard").orderBy("xp", Query.Direction.DESCENDING).limit(50),
            uid = userId,
            clazz = LeaderboardEntry::class.java
        )

    fun observePlatformConfig(userId: String): Flow<PlatformConfig?> = flow {
        val path = "platformConfig/global"
        emitAll(
            db.collection("platformConfig").document("global")
                .snapshots()
                .map {
                    it.toObject(
                        PlatformConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // --- Admin Operations ---
    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> =
        safeCollectionFlow(
            path = "users",
            query = db.collection("users"),
            uid = adminUid,
            clazz = UserProfile::class.java
        )

    suspend fun adminUpdateUserStatus(targetUid: String, role: String, accountStatus: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            val safeRole = if (role == "admin") "admin" else "student"
            val safeStatus = if (accountStatus == "suspended") "suspended" else "active"
            db.collection("users").document(targetUid).update(
                mapOf(
                    "role" to safeRole,
                    "accountStatus" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePlatformConfig(
        dailyAiLimit: Long,
        defaultDailyGoalMinutes: Long,
        announcementBanner: String,
        featuredSubjects: List<String>,
        maintenanceMode: Boolean
    ): Result<Unit> {
        val path = "platformConfig/global"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "dailyAiLimit" to dailyAiLimit.coerceIn(5L, 10000L),
                "defaultDailyGoalMinutes" to defaultDailyGoalMinutes.coerceIn(10L, 720L),
                "announcementBanner" to announcementBanner.trim().take(400),
                "featuredSubjects" to featuredSubjects.map { it.trim().take(60) }.filter { it.isNotBlank() }.take(30),
                "maintenanceMode" to maintenanceMode,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("platformConfig").document("global").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun yesterdayDateKey(): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }

        private fun computeUpdatedStreak(lastDate: String?, currentStreak: Long, today: String): Long {
            return when (lastDate) {
                today -> currentStreak.coerceAtLeast(1L)
                yesterdayDateKey() -> currentStreak + 1L
                else -> 1L
            }
        }
    }
}
