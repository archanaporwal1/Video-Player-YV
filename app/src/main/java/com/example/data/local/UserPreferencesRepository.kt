package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RepeatModeOption
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "yourview_prefs")

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val SUB_ENABLED = booleanPreferencesKey("sub_enabled")
        val SUB_FONT_SIZE = floatPreferencesKey("sub_font_size")
        val SUB_COLOR = longPreferencesKey("sub_color")
        val SUB_BG_OPACITY = floatPreferencesKey("sub_bg_opacity")
        val SUB_SYNC_OFFSET = longPreferencesKey("sub_sync_offset")
        val HAS_SEEDED_QUEUE = booleanPreferencesKey("has_seeded_queue")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }

    val hasSeededQueue: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.HAS_SEEDED_QUEUE] ?: false
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK
    }

    val autoPlayNext: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_PLAY_NEXT] ?: true
    }

    val repeatMode: Flow<RepeatModeOption> = context.dataStore.data.map { prefs ->
        prefs[Keys.REPEAT_MODE]?.let { runCatching { RepeatModeOption.valueOf(it) }.getOrNull() }
            ?: RepeatModeOption.OFF
    }

    val subtitleStyle: Flow<SubtitleStyleConfig> = context.dataStore.data.map { prefs ->
        SubtitleStyleConfig(
            enabled = prefs[Keys.SUB_ENABLED] ?: true,
            fontSizeSp = prefs[Keys.SUB_FONT_SIZE] ?: 18f,
            textColorArgb = prefs[Keys.SUB_COLOR] ?: 0xFFFFFFFFL,
            backgroundOpacity = prefs[Keys.SUB_BG_OPACITY] ?: 0.65f,
            syncOffsetMs = prefs[Keys.SUB_SYNC_OFFSET] ?: 0L
        )
    }

    val recentSearches: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.RECENT_SEARCHES]
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    suspend fun setHasSeededQueue(seeded: Boolean) {
        context.dataStore.edit { it[Keys.HAS_SEEDED_QUEUE] = seeded }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
                ?: emptyList()
            val updated = (listOf(clean) + current).take(8)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.dataStore.edit { prefs ->
            val updated = prefs[Keys.RECENT_SEARCHES]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
                ?: emptyList()
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeOption) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun updateSubtitleStyle(config: SubtitleStyleConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SUB_ENABLED] = config.enabled
            prefs[Keys.SUB_FONT_SIZE] = config.fontSizeSp
            prefs[Keys.SUB_COLOR] = config.textColorArgb
            prefs[Keys.SUB_BG_OPACITY] = config.backgroundOpacity
            prefs[Keys.SUB_SYNC_OFFSET] = config.syncOffsetMs
        }
    }
}
