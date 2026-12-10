package com.example.ui.viewmodel

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.SessionType
import com.example.data.repository.StudyRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PomodoroUiState(
    val sessionType: SessionType = SessionType.FOCUS,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val remainingSeconds: Int = 25 * 60,
    val totalSeconds: Int = 25 * 60,
    val running: Boolean = false,
    val selectedSubject: String = "General",
    val soundEnabled: Boolean = true,
    val completedInCycle: Int = 0,
    val lastSessionFeedback: String? = null
)

class PomodoroViewModel(
    private val studyRepository: StudyRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _state = MutableStateFlow(PomodoroUiState())
    val state: StateFlow<PomodoroUiState> = _state.asStateFlow()

    private var timerJob: Job? = null

    fun syncPreferences(focusMin: Int, shortMin: Int, longMin: Int, soundEnabled: Boolean) {
        val current = _state.value
        val updated = current.copy(
            focusMinutes = focusMin,
            shortBreakMinutes = shortMin,
            longBreakMinutes = longMin,
            soundEnabled = soundEnabled
        )
        _state.value = if (!current.running && current.remainingSeconds == current.totalSeconds) {
            val secs = durationFor(current.sessionType, updated) * 60
            updated.copy(remainingSeconds = secs, totalSeconds = secs)
        } else {
            updated
        }
    }

    fun selectSubject(subject: String) {
        _state.value = _state.value.copy(selectedSubject = subject)
    }

    fun selectSessionType(type: SessionType) {
        timerJob?.cancel()
        val cur = _state.value
        val secs = durationFor(type, cur) * 60
        _state.value = cur.copy(
            sessionType = type,
            running = false,
            remainingSeconds = secs,
            totalSeconds = secs,
            lastSessionFeedback = null
        )
    }

    fun startOrPause() {
        val cur = _state.value
        if (cur.running) {
            timerJob?.cancel()
            _state.value = cur.copy(running = false)
        } else {
            _state.value = cur.copy(running = true, lastSessionFeedback = null)
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    val s = _state.value
                    if (!s.running) break
                    if (s.remainingSeconds <= 1) {
                        completeSession(elapsedMinutes = (s.totalSeconds / 60).coerceAtLeast(1))
                        break
                    } else {
                        _state.value = s.copy(remainingSeconds = s.remainingSeconds - 1)
                    }
                }
            }
        }
    }

    fun reset() {
        timerJob?.cancel()
        val cur = _state.value
        val secs = durationFor(cur.sessionType, cur) * 60
        _state.value = cur.copy(
            running = false,
            remainingSeconds = secs,
            totalSeconds = secs,
            lastSessionFeedback = null
        )
    }

    fun completeEarlyAndLog() {
        timerJob?.cancel()
        val cur = _state.value
        val elapsedMinutes = ((cur.totalSeconds - cur.remainingSeconds) / 60).coerceAtLeast(1)
        completeSession(elapsedMinutes = elapsedMinutes)
    }

    private fun completeSession(elapsedMinutes: Int) {
        val cur = _state.value
        if (cur.soundEnabled) {
            playCompletionBeep()
        }
        val finishedType = cur.sessionType
        val newCycle = if (finishedType == SessionType.FOCUS) cur.completedInCycle + 1 else cur.completedInCycle
        val nextType = when (finishedType) {
            SessionType.FOCUS -> if (newCycle % 4 == 0) SessionType.LONG_BREAK else SessionType.SHORT_BREAK
            SessionType.SHORT_BREAK, SessionType.LONG_BREAK -> SessionType.FOCUS
        }
        val nextSecs = durationFor(nextType, cur) * 60

        _state.value = cur.copy(
            running = false,
            sessionType = nextType,
            remainingSeconds = nextSecs,
            totalSeconds = nextSecs,
            completedInCycle = newCycle
        )

        viewModelScope.launch {
            val res = studyRepository.logStudySession(
                userId = currentUserId,
                subjectName = cur.selectedSubject,
                durationMinutes = elapsedMinutes.toLong(),
                sessionType = finishedType
            )
            res.onSuccess { xp ->
                _state.value = _state.value.copy(
                    lastSessionFeedback = "${finishedType.label} logged ($elapsedMinutes min, +$xp XP)"
                )
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    lastSessionFeedback = err.localizedMessage ?: "Failed to save session."
                )
            }
        }
    }

    fun clearFeedback() {
        _state.value = _state.value.copy(lastSessionFeedback = null)
    }

    private fun durationFor(type: SessionType, s: PomodoroUiState): Int = when (type) {
        SessionType.FOCUS -> s.focusMinutes
        SessionType.SHORT_BREAK -> s.shortBreakMinutes
        SessionType.LONG_BREAK -> s.longBreakMinutes
    }

    private fun playCompletionBeep() {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 450)
        } catch (_: Exception) {
            // Audio hardware unavailable on headless test devices
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
