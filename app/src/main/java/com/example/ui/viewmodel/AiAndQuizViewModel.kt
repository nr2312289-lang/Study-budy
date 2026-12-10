package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.PdfAndFileUtils
import com.example.data.model.AiChatMessage
import com.example.data.model.AiStudyMode
import com.example.data.model.GeneratedQuizQuestion
import com.example.data.model.QuizDifficulty
import com.example.data.model.StudyDocument
import com.example.data.model.StudyLanguage
import com.example.data.repository.AiStudyRepository
import com.example.data.repository.StudyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface AiResponseState {
    data object Idle : AiResponseState
    data object Loading : AiResponseState
    data class Streaming(val partialText: String) : AiResponseState
    data class Success(val text: String) : AiResponseState
    data class Error(val message: String) : AiResponseState
}

sealed interface QuizSessionState {
    data object Setup : QuizSessionState
    data object Generating : QuizSessionState
    data class Active(
        val topic: String,
        val subjectName: String,
        val difficulty: QuizDifficulty,
        val questions: List<GeneratedQuizQuestion>,
        val selectedAnswers: Map<Int, Int>,
        val remainingSeconds: Int,
        val totalSeconds: Int
    ) : QuizSessionState
    data class Review(
        val topic: String,
        val subjectName: String,
        val difficulty: QuizDifficulty,
        val questions: List<GeneratedQuizQuestion>,
        val selectedAnswers: Map<Int, Int>,
        val correctCount: Int,
        val scorePercent: Int,
        val xpEarned: Long
    ) : QuizSessionState
    data class Error(val message: String) : QuizSessionState
}

class AiAndQuizViewModel(
    private val aiRepository: AiStudyRepository,
    private val studyRepository: StudyRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedMode = MutableStateFlow(AiStudyMode.CHAT)
    val selectedMode: StateFlow<AiStudyMode> = _selectedMode.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(StudyLanguage.ENGLISH)
    val selectedLanguage: StateFlow<StudyLanguage> = _selectedLanguage.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _aiState = MutableStateFlow<AiResponseState>(AiResponseState.Idle)
    val aiState: StateFlow<AiResponseState> = _aiState.asStateFlow()

    private val _quizState = MutableStateFlow<QuizSessionState>(QuizSessionState.Setup)
    val quizState: StateFlow<QuizSessionState> = _quizState.asStateFlow()

    private val _docAiState = MutableStateFlow<AiResponseState>(AiResponseState.Idle)
    val docAiState: StateFlow<AiResponseState> = _docAiState.asStateFlow()

    private var quizTimerJob: Job? = null

    fun setMode(mode: AiStudyMode) {
        _selectedMode.value = mode
    }

    fun setLanguage(language: StudyLanguage) {
        _selectedLanguage.value = language
    }

    fun clearChat() {
        _messages.value = emptyList()
        _aiState.value = AiResponseState.Idle
    }

    fun askAiTutor(prompt: String, customMode: AiStudyMode? = null) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        val mode = customMode ?: _selectedMode.value
        val lang = _selectedLanguage.value
        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = cleanPrompt,
            modeLabel = mode.label
        )
        val historyBefore = _messages.value
        _messages.value = historyBefore + userMsg
        _aiState.value = AiResponseState.Loading

        viewModelScope.launch {
            try {
                val reply = aiRepository.streamStudyAssistantResponse(
                    prompt = cleanPrompt,
                    mode = mode,
                    language = lang,
                    history = historyBefore,
                    onChunk = { accumulated ->
                        _aiState.value = AiResponseState.Streaming(accumulated)
                    }
                )
                if (reply.isNotBlank()) {
                    val modelMsg = AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "model",
                        text = reply,
                        modeLabel = mode.label
                    )
                    _messages.value = _messages.value + modelMsg
                    _aiState.value = AiResponseState.Success(reply)
                    studyRepository.incrementAiQueries(currentUserId)
                } else {
                    _aiState.value = AiResponseState.Error("AI returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("AiAndQuizVM", "AI Tutor timed out", e)
                _aiState.value = AiResponseState.Error("Request timed out. Please try a shorter prompt or retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiAndQuizVM", "AI Tutor error", e)
                _aiState.value = AiResponseState.Error(e.localizedMessage ?: "AI Assistant failed.")
            }
        }
    }

    // --- Quiz Engine ---
    fun startAiQuiz(
        topic: String,
        subjectName: String,
        difficulty: QuizDifficulty,
        questionCount: Int
    ) {
        val cleanTopic = topic.trim()
        if (cleanTopic.isBlank()) return
        quizTimerJob?.cancel()
        _quizState.value = QuizSessionState.Generating

        viewModelScope.launch {
            try {
                val questions = aiRepository.generateStructuredQuiz(
                    topic = cleanTopic,
                    subjectName = subjectName,
                    difficulty = difficulty,
                    questionCount = questionCount,
                    language = _selectedLanguage.value
                )
                val totalSeconds = questions.size * 45
                _quizState.value = QuizSessionState.Active(
                    topic = cleanTopic,
                    subjectName = subjectName,
                    difficulty = difficulty,
                    questions = questions,
                    selectedAnswers = emptyMap(),
                    remainingSeconds = totalSeconds,
                    totalSeconds = totalSeconds
                )
                studyRepository.incrementAiQueries(currentUserId)
                startQuizCountdown()
            } catch (e: TimeoutCancellationException) {
                Log.e("AiAndQuizVM", "Quiz generation timed out", e)
                _quizState.value = QuizSessionState.Error("Quiz generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiAndQuizVM", "Quiz generation error", e)
                _quizState.value = QuizSessionState.Error(e.localizedMessage ?: "Failed to generate quiz.")
            }
        }
    }

    private fun startQuizCountdown() {
        quizTimerJob?.cancel()
        quizTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _quizState.value
                if (current !is QuizSessionState.Active) break
                if (current.remainingSeconds <= 1) {
                    submitQuiz()
                    break
                } else {
                    _quizState.value = current.copy(remainingSeconds = current.remainingSeconds - 1)
                }
            }
        }
    }

    fun selectQuizAnswer(questionIndex: Int, optionIndex: Int) {
        val current = _quizState.value as? QuizSessionState.Active ?: return
        _quizState.value = current.copy(
            selectedAnswers = current.selectedAnswers + (questionIndex to optionIndex)
        )
    }

    fun submitQuiz() {
        quizTimerJob?.cancel()
        val active = _quizState.value as? QuizSessionState.Active ?: return
        val correctCount = active.questions.indices.count { idx ->
            active.selectedAnswers[idx] == active.questions[idx].correctIndex
        }
        val total = active.questions.size.coerceAtLeast(1)
        val percent = ((correctCount * 100.0) / total).toInt().coerceIn(0, 100)
        val elapsedSeconds = (active.totalSeconds - active.remainingSeconds).coerceAtLeast(0)

        viewModelScope.launch {
            val xpResult = studyRepository.saveQuizResult(
                userId = currentUserId,
                topic = active.topic,
                subjectName = active.subjectName,
                difficulty = active.difficulty,
                totalQuestions = total,
                correctAnswers = correctCount,
                durationSeconds = elapsedSeconds
            )
            val xpEarned = xpResult.getOrDefault(0L)
            _quizState.value = QuizSessionState.Review(
                topic = active.topic,
                subjectName = active.subjectName,
                difficulty = active.difficulty,
                questions = active.questions,
                selectedAnswers = active.selectedAnswers,
                correctCount = correctCount,
                scorePercent = percent,
                xpEarned = xpEarned
            )
        }
    }

    fun resetQuizToSetup() {
        quizTimerJob?.cancel()
        _quizState.value = QuizSessionState.Setup
    }

    // --- Document AI Summarization & Q&A ---
    fun analyzeDocument(doc: StudyDocument, promptQuestion: String?) {
        _docAiState.value = AiResponseState.Loading
        viewModelScope.launch {
            try {
                val file = File(doc.localPath)
                if (!file.exists()) {
                    _docAiState.value = AiResponseState.Error("Local file not found on this device. Re-upload to analyze.")
                    return@launch
                }
                val isPdf = doc.mimeType.contains("pdf", ignoreCase = true) ||
                    doc.fileName.endsWith(".pdf", ignoreCase = true)
                val bitmaps = if (isPdf) PdfAndFileUtils.renderPdfPagesToBitmaps(file, maxPages = 4) else emptyList()
                val textExtract = if (!isPdf) PdfAndFileUtils.readTextPreview(file) else null

                if (bitmaps.isEmpty() && textExtract.isNullOrBlank()) {
                    _docAiState.value = AiResponseState.Error("Could not extract readable pages or text from this file.")
                    return@launch
                }

                val task = promptQuestion?.takeIf { it.isNotBlank() }
                    ?: "Provide a clear, structured study summary of this document with key concepts, formulas/definitions, and 3 quick self-check questions."

                val result = aiRepository.analyzeDocumentStream(
                    title = doc.title,
                    questionOrTask = task,
                    pageBitmaps = bitmaps,
                    textContent = textExtract,
                    language = _selectedLanguage.value,
                    onChunk = { accumulated ->
                        _docAiState.value = AiResponseState.Streaming(accumulated)
                    }
                )
                if (result.isNotBlank()) {
                    _docAiState.value = AiResponseState.Success(result)
                    if (promptQuestion.isNullOrBlank()) {
                        studyRepository.updateDocumentSummary(currentUserId, doc.id, result)
                    }
                    studyRepository.incrementAiQueries(currentUserId)
                } else {
                    _docAiState.value = AiResponseState.Error("AI returned an empty analysis.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("AiAndQuizVM", "Document analysis timed out", e)
                _docAiState.value = AiResponseState.Error("Document analysis timed out. Try a smaller file.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiAndQuizVM", "Document analysis error", e)
                _docAiState.value = AiResponseState.Error(e.localizedMessage ?: "Failed to analyze document.")
            }
        }
    }

    fun clearDocAiState() {
        _docAiState.value = AiResponseState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        quizTimerJob?.cancel()
    }
}
