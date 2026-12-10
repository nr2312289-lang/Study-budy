package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiChatMessage
import com.example.data.model.AiStudyMode
import com.example.data.model.GeneratedQuizQuestion
import com.example.data.model.QuizDifficulty
import com.example.data.model.StudyLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStudyRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiStudyRepository {

    private fun buildTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are StudyVerse AI Tutor, a clear, encouraging academic mentor. " +
                        "Provide accurate, well-structured educational explanations using clean headings and bullet points. " +
                        "Support both English and Hindi seamlessly as requested."
                )
            }
        )

    private val primaryTextModel by lazy {
        buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "quizTitle" to Schema.string(description = "Title of the quiz"),
            "questions" to Schema.array(
                description = "List of multiple-choice questions",
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Question prompt"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 answer choices"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index (0..3) of the correct option"),
                        "explanation" to Schema.string(description = "Concise explanation of why the answer is correct")
                    )
                )
            )
        )
    )

    private fun buildQuizConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quizSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildQuizConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildQuizConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryTextModel,
        fallback: GenerativeModel = fallbackTextModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamStudyAssistantResponse(
        prompt: String,
        mode: AiStudyMode,
        language: StudyLanguage,
        history: List<AiChatMessage>,
        onChunk: (String) -> Unit
    ): String {
        val fullPrompt = "${language.promptDirective}\n\nTask Mode: ${mode.label} — ${mode.instruction}\n\nStudent Request:\n$prompt"
        val chatHistory: List<Content> = history.takeLast(8).map { msg ->
            content(if (msg.role == "user") "user" else "model") {
                text(msg.text)
            }
        }

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateStructuredQuiz(
        topic: String,
        subjectName: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        language: StudyLanguage
    ): List<GeneratedQuizQuestion> {
        val count = questionCount.coerceIn(3, 10)
        val prompt = buildString {
            appendLine(language.promptDirective)
            appendLine("Create exactly $count multiple-choice questions for subject '$subjectName' on topic '$topic'.")
            appendLine("Difficulty: ${difficulty.label}.")
            appendLine("Each question must have exactly 4 distinct options and correctIndex from 0 to 3, plus a short helpful explanation.")
        }

        val jsonString = runWithFallback(
            primary = primaryQuizModel,
            fallback = fallbackQuizModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("Model returned an empty quiz payload.")
        }

        val root = JSONObject(jsonString)
        val arr = root.getJSONArray("questions")
        val questions = mutableListOf<GeneratedQuizQuestion>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val optionsJson = obj.getJSONArray("options")
            val opts = (0 until optionsJson.length()).map { optionsJson.getString(it) }
            if (opts.size >= 2) {
                val idx = obj.optInt("correctIndex", 0).coerceIn(0, opts.lastIndex)
                questions.add(
                    GeneratedQuizQuestion(
                        question = obj.getString("question"),
                        options = opts,
                        correctIndex = idx,
                        explanation = obj.optString("explanation", "")
                    )
                )
            }
        }
        if (questions.isEmpty()) error("No valid quiz questions were generated.")
        return questions
    }

    suspend fun analyzeDocumentStream(
        title: String,
        questionOrTask: String,
        pageBitmaps: List<Bitmap>,
        textContent: String?,
        language: StudyLanguage,
        onChunk: (String) -> Unit
    ): String {
        val promptContent = content {
            text("${language.promptDirective}\n\nDocument Title: $title\nRequest: $questionOrTask")
            if (!textContent.isNullOrBlank()) {
                text("\nDocument Text Extract:\n${textContent.take(12000)}")
            }
            pageBitmaps.take(4).forEach { bmp ->
                image(bmp)
            }
        }

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }
}
