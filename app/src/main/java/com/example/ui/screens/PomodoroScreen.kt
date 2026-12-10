package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppPreferences
import com.example.data.model.SessionType
import com.example.data.model.StudySession
import com.example.data.model.Subject
import com.example.data.model.UiState
import com.example.data.repository.StudyRepository
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.PomodoroViewModel
import java.util.Locale

@Composable
fun PomodoroScreen(
    pomodoroViewModel: PomodoroViewModel,
    subjectsState: UiState<List<Subject>>,
    sessionsState: UiState<List<StudySession>>,
    preferences: AppPreferences,
    onToggleSound: (Boolean) -> Unit,
    onSaveDurations: (Int, Int, Int) -> Unit
) {
    val state by pomodoroViewModel.state.collectAsStateWithLifecycle()
    val subjects = (subjectsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val subjectNames = remember(subjects) {
        (listOf("General") + subjects.map { it.name }).distinct()
    }

    LaunchedEffect(preferences) {
        pomodoroViewModel.syncPreferences(
            preferences.focusMinutes,
            preferences.shortBreakMinutes,
            preferences.longBreakMinutes,
            preferences.soundEnabled
        )
    }

    var showSettingsDialog by remember { mutableStateOf(false) }

    val todayKey = remember { StudyRepository.todayDateKey() }
    val todaySessions = remember(sessions, todayKey) {
        sessions.filter { it.dateKey == todayKey }
    }
    val todayFocusMins = remember(todaySessions) {
        todaySessions.filter { it.sessionType == SessionType.FOCUS.name }.sumOf { it.durationMinutes }
    }

    val progress = if (state.totalSeconds > 0) {
        1f - (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat())
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(400),
        label = "pomodoro_ring"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pomodoro Focus", style = MaterialTheme.typography.headlineMedium)
                Row {
                    IconButton(
                        onClick = { onToggleSound(!preferences.soundEnabled) },
                        modifier = Modifier.testTag("pomodoro_sound_toggle")
                    ) {
                        Icon(
                            imageVector = if (preferences.soundEnabled) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = "Toggle timer sound"
                        )
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("pomodoro_settings_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Timer durations")
                    }
                }
            }
        }

        // Session Type Tabs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SessionType.entries.forEach { type ->
                    FilterChip(
                        selected = state.sessionType == type,
                        onClick = { pomodoroViewModel.selectSessionType(type) },
                        label = { Text(type.label) },
                        modifier = Modifier.weight(1f).testTag("pomodoro_tab_${type.name.lowercase()}")
                    )
                }
            }
        }

        // Subject selector
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjectNames) { sub ->
                    FilterChip(
                        selected = state.selectedSubject == sub,
                        onClick = { pomodoroViewModel.selectSubject(sub) },
                        label = { Text(sub) }
                    )
                }
            }
        }

        // Timer Ring Card
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(230.dp)
                    ) {
                        val ringColor = if (state.sessionType == SessionType.FOCUS) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            EmeraldSuccess
                        }
                        val trackColor = MaterialTheme.colorScheme.surfaceVariant
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 14.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = animatedProgress * 360f,
                                useCenter = false,
                                style = Stroke(stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val mins = state.remainingSeconds / 60
                            val secs = state.remainingSeconds % 60
                            Text(
                                text = String.format(Locale.US, "%02d:%02d", mins, secs),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 44.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${state.sessionType.label} • ${state.selectedSubject}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { pomodoroViewModel.reset() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(50.dp).testTag("pomodoro_reset_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset timer")
                        }
                        Button(
                            onClick = { pomodoroViewModel.startOrPause() },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(52.dp).width(150.dp).testTag("pomodoro_start_pause_button")
                        ) {
                            Icon(
                                imageVector = if (state.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.running) "Pause" else "Start"
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.running) "Pause" else "Start")
                        }
                        OutlinedButton(
                            onClick = { pomodoroViewModel.completeEarlyAndLog() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(50.dp).testTag("pomodoro_complete_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Complete and log session")
                        }
                    }

                    if (state.lastSessionFeedback != null) {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = state.lastSessionFeedback!!,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Daily Stats Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$todayFocusMins min", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Focused Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${todaySessions.size}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.secondary)
                        Text("Sessions Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${state.completedInCycle}/4", style = MaterialTheme.typography.headlineMedium, color = EmeraldSuccess)
                        Text("Cycle Progress", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Recent Focus Log
        item {
            Text("Session History", style = MaterialTheme.typography.titleMedium)
        }
        if (sessions.isEmpty()) {
            item {
                Text(
                    "Complete a focus cycle or tap the check button to log study time and earn XP.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(sessions.reversed().take(10), key = { it.id }) { sess ->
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
                        Column {
                            Text("${sess.subjectName} (${sess.sessionType})", style = MaterialTheme.typography.titleMedium)
                            Text("${sess.dateKey} • ${sess.durationMinutes} minutes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "+${sess.xpEarned} XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        var focusStr by remember { mutableStateOf(preferences.focusMinutes.toString()) }
        var shortStr by remember { mutableStateOf(preferences.shortBreakMinutes.toString()) }
        var longStr by remember { mutableStateOf(preferences.longBreakMinutes.toString()) }
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("Pomodoro Durations (min)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = focusStr,
                        onValueChange = { focusStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Focus (5–90)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = shortStr,
                        onValueChange = { shortStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Short Break (1–30)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = longStr,
                        onValueChange = { longStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Long Break (5–60)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveDurations(
                        focusStr.toIntOrNull() ?: 25,
                        shortStr.toIntOrNull() ?: 5,
                        longStr.toIntOrNull() ?: 15
                    )
                    showSettingsDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("Cancel") }
            }
        )
    }
}
