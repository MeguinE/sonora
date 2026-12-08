package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sonora_prefs")

data class PlayerPreferences(
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0, // 0 = OFF, 1 = ALL, 2 = ONE
    val playbackSpeed: Float = 1.0f,
    val darkTheme: Boolean = true,
    val lockScreenModeEnabled: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LOCK_SCREEN_MODE = booleanPreferencesKey("lock_screen_mode")
    }

    val preferences: Flow<PlayerPreferences> = context.dataStore.data.map { prefs ->
        PlayerPreferences(
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            lockScreenModeEnabled = prefs[Keys.LOCK_SCREEN_MODE] ?: false
        )
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: Int) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setLockScreenMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOCK_SCREEN_MODE] = enabled }
    }
}
