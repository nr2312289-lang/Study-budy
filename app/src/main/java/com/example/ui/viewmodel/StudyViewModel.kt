package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.LeaderboardEntry
import com.example.data.model.PlatformConfig
import com.example.data.model.QuizResult
import com.example.data.model.SmartNote
import com.example.data.model.StudyDocument
import com.example.data.model.StudySession
import com.example.data.model.StudyTask
import com.example.data.model.Subject
import com.example.data.model.TaskPriority
import com.example.data.model.TaskType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.StudyRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudyViewModel(
    private val repository: StudyRepository,
    private val currentUserId: String,
    currentUser: FirebaseUser?
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(tag, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("StudyVM_Profile")

    val notes: StateFlow<UiState<List<SmartNote>>> =
        repository.observeNotes(currentUserId).toUiStateFlow("StudyVM_Notes")

    val subjects: StateFlow<UiState<List<Subject>>> =
        repository.observeSubjects(currentUserId).toUiStateFlow("StudyVM_Subjects")

    val studyTasks: StateFlow<UiState<List<StudyTask>>> =
        repository.observeStudyTasks(currentUserId).toUiStateFlow("StudyVM_Tasks")

    val studySessions: StateFlow<UiState<List<StudySession>>> =
        repository.observeStudySessions(currentUserId).toUiStateFlow("StudyVM_Sessions")

    val quizResults: StateFlow<UiState<List<QuizResult>>> =
        repository.observeQuizResults(currentUserId).toUiStateFlow("StudyVM_Quizzes")

    val documents: StateFlow<UiState<List<StudyDocument>>> =
        repository.observeDocuments(currentUserId).toUiStateFlow("StudyVM_Docs")

    val leaderboard: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard(currentUserId).toUiStateFlow("StudyVM_Leaderboard")

    val platformConfig: StateFlow<UiState<PlatformConfig?>> =
        repository.observePlatformConfig(currentUserId).toUiStateFlow("StudyVM_Config")

    private val _adminUsers = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val adminUsers: StateFlow<UiState<List<UserProfile>>> = _adminUsers.asStateFlow()

    init {
        viewModelScope.launch {
            if (currentUser != null) {
                repository.ensureUserProfile(currentUser)
            }
            val admin = repository.checkIsAdmin(currentUserId)
            _isAdmin.value = admin
            if (admin) {
                launch {
                    repository.observeAllUsers(currentUserId)
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            _adminUsers.value = UiState.Error(
                                (firestoreError ?: error).localizedMessage ?: "Admin access restricted"
                            )
                        }
                        .collect { users ->
                            _adminUsers.value = UiState.Success(users)
                        }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun updateDailyGoal(minutes: Long) {
        viewModelScope.launch {
            repository.updateDailyGoal(currentUserId, minutes)
                .onSuccess { _statusMessage.value = "Daily goal updated to $minutes min." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update goal." }
        }
    }

    fun claimChallenge(challengeKey: String, rewardXp: Long) {
        viewModelScope.launch {
            repository.claimDailyChallenge(currentUserId, challengeKey, rewardXp)
                .onSuccess { _statusMessage.value = "+$rewardXp XP claimed!" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to claim reward." }
        }
    }

    // Notes
    fun saveNote(
        noteId: String?,
        title: String,
        content: String,
        subjectName: String,
        pinned: Boolean,
        tags: List<String>,
        onSaved: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveNote(currentUserId, noteId, title, content, subjectName, pinned, tags)
                .onSuccess { savedId ->
                    _statusMessage.value = if (noteId == null) "Note created (+15 XP)" else "Note saved"
                    onSaved(savedId)
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not save note." }
        }
    }

    fun togglePinNote(noteId: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinNote(currentUserId, noteId, pinned)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not update pin." }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(currentUserId, noteId)
                .onSuccess { _statusMessage.value = "Note deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not delete note." }
        }
    }

    // Subjects & Tasks
    fun addSubject(name: String, colorHex: String, targetHours: Long, examDate: String?) {
        viewModelScope.launch {
            repository.saveSubject(currentUserId, name, colorHex, targetHours, examDate)
                .onSuccess { _statusMessage.value = "Subject '$name' added" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not add subject." }
        }
    }

    fun deleteSubject(subjectId: String) {
        viewModelScope.launch {
            repository.deleteSubject(currentUserId, subjectId)
                .onSuccess { _statusMessage.value = "Subject removed" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not delete subject." }
        }
    }

    fun addStudyTask(
        title: String,
        subjectName: String,
        scheduledDate: String,
        timeSlot: String,
        durationMinutes: Long,
        taskType: TaskType,
        priority: TaskPriority,
        notes: String?
    ) {
        viewModelScope.launch {
            repository.saveStudyTask(
                currentUserId, title, subjectName, scheduledDate, timeSlot,
                durationMinutes, taskType, priority, notes
            )
                .onSuccess { _statusMessage.value = "Added to study schedule" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not create task." }
        }
    }

    fun toggleTaskCompleted(taskId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleTaskCompletion(currentUserId, taskId, completed)
                .onSuccess {
                    if (completed) _statusMessage.value = "Task completed (+25 XP)"
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not update task." }
        }
    }

    fun deleteStudyTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteStudyTask(currentUserId, taskId)
                .onSuccess { _statusMessage.value = "Task removed" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not remove task." }
        }
    }

    // Documents
    fun saveDocument(
        title: String,
        subjectName: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        localPath: String
    ) {
        viewModelScope.launch {
            repository.saveDocumentMetadata(
                currentUserId, title, subjectName, fileName, mimeType, sizeBytes, localPath
            )
                .onSuccess { _statusMessage.value = "Document uploaded to StudyVerse" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save file metadata." }
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            repository.deleteDocument(currentUserId, docId)
                .onSuccess { _statusMessage.value = "Document deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete document." }
        }
    }

    // Admin actions
    fun adminUpdateUser(targetUid: String, role: String, status: String) {
        viewModelScope.launch {
            repository.adminUpdateUserStatus(targetUid, role, status)
                .onSuccess { _statusMessage.value = "User account updated" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Admin update denied." }
        }
    }

    fun adminSavePlatformConfig(
        dailyAiLimit: Long,
        defaultDailyGoalMinutes: Long,
        banner: String,
        subjects: List<String>,
        maintenanceMode: Boolean
    ) {
        viewModelScope.launch {
            repository.savePlatformConfig(
                dailyAiLimit, defaultDailyGoalMinutes, banner, subjects, maintenanceMode
            )
                .onSuccess { _statusMessage.value = "Platform settings saved" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save settings." }
        }
    }
}
