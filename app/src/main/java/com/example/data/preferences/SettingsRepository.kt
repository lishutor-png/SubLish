package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "sublish_settings")

data class SubLishSettings(
  val previewFontSizeSp: Float = 16f,
  val defaultPlaybackSpeed: Float = 1.0f,
  val autoScrollToActiveCue: Boolean = true,
  val highlightCueErrors: Boolean = true,
)

class SettingsRepository(private val context: Context) {
  private object Keys {
    val PREVIEW_FONT_SIZE = floatPreferencesKey("preview_font_size_sp")
    val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
    val AUTO_SCROLL = booleanPreferencesKey("auto_scroll_to_active_cue")
    val HIGHLIGHT_ERRORS = booleanPreferencesKey("highlight_cue_errors")
  }

  val settingsFlow: Flow<SubLishSettings> =
    context.settingsDataStore.data.map { prefs ->
      SubLishSettings(
        previewFontSizeSp = prefs[Keys.PREVIEW_FONT_SIZE] ?: 16f,
        defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
        autoScrollToActiveCue = prefs[Keys.AUTO_SCROLL] ?: true,
        highlightCueErrors = prefs[Keys.HIGHLIGHT_ERRORS] ?: true,
      )
    }

  suspend fun setPreviewFontSizeSp(sizeSp: Float) {
    context.settingsDataStore.edit { it[Keys.PREVIEW_FONT_SIZE] = sizeSp.coerceIn(12f, 26f) }
  }

  suspend fun setDefaultPlaybackSpeed(speed: Float) {
    context.settingsDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.5f, 2.0f) }
  }

  suspend fun setAutoScrollToActiveCue(enabled: Boolean) {
    context.settingsDataStore.edit { it[Keys.AUTO_SCROLL] = enabled }
  }

  suspend fun setHighlightCueErrors(enabled: Boolean) {
    context.settingsDataStore.edit { it[Keys.HIGHLIGHT_ERRORS] = enabled }
  }
}
