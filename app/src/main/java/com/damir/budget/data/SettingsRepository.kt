package com.damir.budget.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class AccentColor(val label: String) {
    GREEN("Зелёный"),
    BLUE("Синий"),
    VIOLET("Фиолетовый"),
    ORANGE("Оранжевый"),
    PINK("Розовый")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val accentColor: AccentColor = AccentColor.GREEN
)

private val Context.settingsDataStore by preferencesDataStore(name = "budget_settings")

class SettingsRepository(private val context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val reminders = booleanPreferencesKey("reminders_enabled")
        val accent = stringPreferencesKey("accent_color")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val theme = prefs[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        val accent = prefs[Keys.accent]?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() } ?: AccentColor.GREEN
        AppSettings(
            themeMode = theme,
            remindersEnabled = prefs[Keys.reminders] ?: true,
            accentColor = accent
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.theme] = mode.name }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.reminders] = enabled }
    }

    suspend fun setAccentColor(color: AccentColor) {
        dataStore.edit { it[Keys.accent] = color.name }
    }
}
