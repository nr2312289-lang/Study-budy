package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studyDataStore: DataStore<Preferences> by preferencesDataStore(name = "studyverse_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun safeValueOf(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val soundEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = true
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
        val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val DAILY_REMINDER_ENABLED = booleanPreferencesKey("daily_reminder_enabled")
    }

    val preferences: Flow<AppPreferences> = context.studyDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = ThemeMode.safeValueOf(prefs[Keys.THEME_MODE]),
            focusMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(5, 90),
            shortBreakMinutes = (prefs[Keys.SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 30),
            longBreakMinutes = (prefs[Keys.LONG_BREAK_MINUTES] ?: 15).coerceIn(5, 60),
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            dailyReminderEnabled = prefs[Keys.DAILY_REMINDER_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.studyDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPomodoroDurations(focus: Int, shortBreak: Int, longBreak: Int) {
        context.studyDataStore.edit {
            it[Keys.FOCUS_MINUTES] = focus.coerceIn(5, 90)
            it[Keys.SHORT_BREAK_MINUTES] = shortBreak.coerceIn(1, 30)
            it[Keys.LONG_BREAK_MINUTES] = longBreak.coerceIn(5, 60)
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.studyDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setDailyReminderEnabled(enabled: Boolean) {
        context.studyDataStore.edit { it[Keys.DAILY_REMINDER_ENABLED] = enabled }
    }
}
