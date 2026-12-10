package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskType(val label: String) {
    STUDY("Study"),
    EXAM("Exam"),
    REVISION("Revision"),
    ASSIGNMENT("Assignment");

    companion object {
        fun safeValueOf(raw: String?): TaskType =
            entries.firstOrNull { it.name == raw } ?: STUDY
    }
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun safeValueOf(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class SessionType(val label: String) {
    FOCUS("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break");

    companion object {
        fun safeValueOf(raw: String?): SessionType =
            entries.firstOrNull { it.name == raw } ?: FOCUS
    }
}

enum class QuizDifficulty(val label: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard");

    companion object {
        fun safeValueOf(raw: String?): QuizDifficulty =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class StudyLanguage(val label: String, val promptDirective: String) {
    ENGLISH("English", "Respond in clear, structured English."),
    HINDI("हिन्दी (Hindi)", "Respond in clear, structured Hindi (Devanagari script) while keeping technical terms understandable.")
}

enum class AiStudyMode(val label: String, val instruction: String) {
    CHAT("Ask Tutor", "Answer the student's question thoroughly with clear headings and examples."),
    EXPLAIN_SIMPLE("Explain Simply", "Explain this topic in simple, beginner-friendly language with analogies."),
    SHORT_NOTES("Short Notes", "Generate crisp, exam-ready bullet-point short notes and key formulas/facts."),
    LONG_ANSWER("Long Answer", "Write a detailed, well-structured long-form exam answer with introduction, key points, and conclusion."),
    SUMMARIZE("Summarize", "Summarize the chapter or text into core themes, key takeaways, and definitions."),
    REVISION_PLAN("Revision Plan", "Create a practical, time-blocked revision plan with milestones and active recall steps.")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Student",
    val email: String? = null,
    val photoUrl: String? = null,
    val role: String = "student",
    val accountStatus: String = "active",
    val dailyGoalMinutes: Long = 60L,
    val totalStudyMinutes: Long = 0L,
    val completedTasksCount: Long = 0L,
    val currentStreak: Long = 0L,
    val lastStudyDate: String? = null,
    val xp: Long = 0L,
    val level: Long = 1L,
    val quizzesCompleted: Long = 0L,
    val notesCount: Long = 0L,
    val pomodoroSessions: Long = 0L,
    val aiQueriesUsed: Long = 0L,
    val claimedChallenges: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SmartNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val subjectName: String = "General",
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: String = "#4F46E5",
    val targetHours: Long = 10L,
    val examDate: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subjectName: String = "General",
    val scheduledDate: String = "",
    val timeSlot: String = "09:00 AM",
    val durationMinutes: Long = 45L,
    val taskType: String = TaskType.STUDY.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectName: String = "General",
    val durationMinutes: Long = 25L,
    val sessionType: String = SessionType.FOCUS.name,
    val xpEarned: Long = 50L,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizResult(
    @DocumentId val id: String = "",
    val userId: String = "",
    val topic: String = "",
    val subjectName: String = "General",
    val difficulty: String = QuizDifficulty.MEDIUM.name,
    val totalQuestions: Long = 0L,
    val correctAnswers: Long = 0L,
    val scorePercent: Long = 0L,
    val durationSeconds: Long = 0L,
    val xpEarned: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subjectName: String = "General",
    val fileName: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L,
    val localPath: String = "",
    val aiSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Student",
    val photoUrl: String? = null,
    val xp: Long = 0L,
    val level: Long = 1L,
    val currentStreak: Long = 0L,
    val totalStudyMinutes: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformConfig(
    @DocumentId val id: String = "",
    val dailyAiLimit: Long = 50L,
    val defaultDailyGoalMinutes: Long = 60L,
    val announcementBanner: String = "Welcome to StudyVerse — Stay consistent, earn XP, and master your subjects!",
    val featuredSubjects: List<String> = listOf("Mathematics", "Physics", "Computer Science", "Chemistry", "Biology", "History"),
    val maintenanceMode: Boolean = false,
    val updatedBy: String = "system",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedQuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class AiChatMessage(
    val id: String,
    val role: String, // "user" or "model"
    val text: String,
    val modeLabel: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
