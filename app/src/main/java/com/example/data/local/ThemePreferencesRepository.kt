package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.StudioThemeId
import com.example.ui.theme.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "novabeat_prefs")

data class StudioPreferences(
    val themeId: StudioThemeId = StudioThemeId.NEON_CYBER,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.WAVEFORM,
    val offlineOnlyMode: Boolean = false,
    val hapticBeatEnabled: Boolean = true,
    val artistName: String = "Créateur NovaBeat",
    val customGeminiApiKey: String = "",
    val useCustomApiKey: Boolean = false
)

class ThemePreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val OFFLINE_ONLY_MODE = booleanPreferencesKey("offline_only_mode")
        val HAPTIC_BEAT = booleanPreferencesKey("haptic_beat")
        val ARTIST_NAME = stringPreferencesKey("artist_name")
        val CUSTOM_GEMINI_API_KEY = stringPreferencesKey("custom_gemini_api_key")
        val USE_CUSTOM_API_KEY = booleanPreferencesKey("use_custom_api_key")
    }

    val preferencesFlow: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        val savedKey = prefs[Keys.CUSTOM_GEMINI_API_KEY]?.trim().orEmpty()
        StudioPreferences(
            themeId = StudioThemeId.fromId(prefs[Keys.THEME_ID]),
            visualizerStyle = VisualizerStyle.fromId(prefs[Keys.VISUALIZER_STYLE]),
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY_MODE] ?: false,
            hapticBeatEnabled = prefs[Keys.HAPTIC_BEAT] ?: true,
            artistName = prefs[Keys.ARTIST_NAME]?.takeIf { it.isNotBlank() } ?: "Créateur NovaBeat",
            customGeminiApiKey = savedKey,
            useCustomApiKey = savedKey.isNotBlank() && (prefs[Keys.USE_CUSTOM_API_KEY] ?: true)
        )
    }

    suspend fun setTheme(themeId: StudioThemeId) {
        context.studioDataStore.edit { it[Keys.THEME_ID] = themeId.name }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.studioDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.OFFLINE_ONLY_MODE] = enabled }
    }

    suspend fun setHapticBeat(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.HAPTIC_BEAT] = enabled }
    }

    suspend fun setArtistName(name: String) {
        val clean = name.trim().ifBlank { "Créateur NovaBeat" }.take(60)
        context.studioDataStore.edit { it[Keys.ARTIST_NAME] = clean }
    }

    suspend fun setCustomGeminiApiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.studioDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_GEMINI_API_KEY] = clean
            prefs[Keys.USE_CUSTOM_API_KEY] = clean.isNotBlank()
        }
    }

    suspend fun setUseCustomApiKey(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            val hasKey = !prefs[Keys.CUSTOM_GEMINI_API_KEY].isNullOrBlank()
            prefs[Keys.USE_CUSTOM_API_KEY] = enabled && hasKey
        }
    }
}
