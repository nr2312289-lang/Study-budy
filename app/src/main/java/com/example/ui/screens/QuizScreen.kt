package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.QuizDifficulty
import com.example.data.model.QuizResult
import com.example.data.model.Subject
import com.example.data.model.UiState
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RoseAlert
import com.example.ui.viewmodel.AiAndQuizViewModel
import com.example.ui.viewmodel.QuizSessionState
import java.util.Locale

@Composable
fun QuizScreen(
    aiQuizViewModel: AiAndQuizViewModel,
    subjectsState: UiState<List<Subject>>,
    quizResultsState: UiState<List<QuizResult>>
) {
    val quizState by aiQuizViewModel.quizState.collectAsStateWithLifecycle()
    val subjects = (subjectsState as? UiState.Success)?.data.orEmpty()
    val history = (quizResultsState as? UiState.Success)?.data.orEmpty()
    val subjectNames = remember(subjects) {
        (listOf("General") + subjects.map { it.name }).distinct()
    }

    var topic by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf(subjectNames.first()) }
    var difficulty by remember { mutableStateOf(QuizDifficulty.MEDIUM) }
    var questionCount by remember { mutableIntStateOf(5) }

    when (val state = quizState) {
        is QuizSessionState.Generating -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Generating your AI exam...", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Crafting MCQs with explanations using Gemini",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is QuizSessionState.Active -> {
            val mins = state.remainingSeconds / 60
            val secs = state.remainingSeconds % 60
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(state.topic, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${state.selectedAnswers.size}/${state.questions.size} answered • ${state.difficulty.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", mins, secs),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(state.questions) { qIndex, q ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Q${qIndex + 1}. ${q.question}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(10.dp))
                                q.options.forEachIndexed { oIndex, opt ->
                                    val selected = state.selectedAnswers[qIndex] == oIndex
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { aiQuizViewModel.selectQuizAnswer(qIndex, oIndex) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = selected,
                                                onClick = { aiQuizViewModel.selectQuizAnswer(qIndex, oIndex) }
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(opt, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = { aiQuizViewModel.submitQuiz() },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_quiz_button")
                        ) {
                            Text("Submit Exam & Calculate Score")
                        }
                    }
                }
            }
        }

        is QuizSessionState.Review -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Exam Results", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${state.scorePercent}%",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${state.correctCount} / ${state.questions.size} Correct • +${state.xpEarned} XP",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { aiQuizViewModel.resetQuizToSetup() },
                                modifier = Modifier.testTag("quiz_new_exam_button")
                            ) {
                                Text("Take Another Quiz")
                            }
                        }
                    }
                }

                itemsIndexed(state.questions) { idx, q ->
                    val chosen = state.selectedAnswers[idx]
                    val isRight = chosen == q.correctIndex
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isRight) Icons.Default.CheckCircle else Icons.Default.Close,
                                    contentDescription = if (isRight) "Correct" else "Incorrect",
                                    tint = if (isRight) EmeraldSuccess else RoseAlert
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Q${idx + 1}. ${q.question}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Your answer: ${chosen?.let { q.options.getOrNull(it) } ?: "Not answered"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isRight) EmeraldSuccess else RoseAlert
                            )
                            Text(
                                text = "Correct answer: ${q.options.getOrElse(q.correctIndex) { "" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldSuccess
                            )
                            if (q.explanation.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = q.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        else -> {
            // Setup + Error + Score History + Subject Performance
            val subjectStats = remember(history) {
                history.groupBy { it.subjectName }.mapValues { (_, list) ->
                    list.map { it.scorePercent }.average().toInt()
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text("Quiz & Exam Studio", style = MaterialTheme.typography.headlineMedium)
                }

                if (state is QuizSessionState.Error) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Generate AI Exam", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(
                                value = topic,
                                onValueChange = { topic = it },
                                label = { Text("Topic (e.g., Thermodynamics, French Revolution)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("quiz_topic_input")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(subjectNames) { s ->
                                    FilterChip(
                                        selected = selectedSubject == s,
                                        onClick = { selectedSubject = s },
                                        label = { Text(s) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuizDifficulty.entries.forEach { d ->
                                    FilterChip(
                                        selected = difficulty == d,
                                        onClick = { difficulty = d },
                                        label = { Text(d.label) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(5, 10).forEach { count ->
                                    FilterChip(
                                        selected = questionCount == count,
                                        onClick = { questionCount = count },
                                        label = { Text("$count Questions") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    aiQuizViewModel.startAiQuiz(topic, selectedSubject, difficulty, questionCount)
                                },
                                enabled = topic.isNotBlank(),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_quiz_button")
                            ) {
                                Text("Start Timed Quiz")
                            }
                        }
                    }
                }

                if (subjectStats.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Subject-wise Performance", style = MaterialTheme.typography.titleMedium)
                                subjectStats.forEach { (sub, avg) ->
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(sub, style = MaterialTheme.typography.bodyMedium)
                                            Text("$avg%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { (avg / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Score History (${history.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (history.isEmpty()) {
                    item {
                        Text(
                            "No quizzes completed yet. Enter any topic above to launch an interactive timed exam.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(history.reversed(), key = { it.id }) { res ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.topic, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${res.subjectName} • ${res.difficulty} • ${res.correctAnswers}/${res.totalQuestions}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${res.scorePercent}%",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (res.scorePercent >= 70) EmeraldSuccess else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
