package com.pixelcue.app.data

import android.content.Context
import android.content.SharedPreferences
import com.pixelcue.app.model.AppSettings
import com.pixelcue.app.model.PlaybackMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()

    private val _settingsFlow = MutableStateFlow(readSettings())
    val settingsFlow: StateFlow<AppSettings> = _settingsFlow.asStateFlow()

    val currentSettings: AppSettings
        get() = _settingsFlow.value

    fun updatePlaybackMode(mode: PlaybackMode) {
        updateSettings { current ->
            prefs.edit().putString(KEY_PLAYBACK_MODE, mode.name).apply()
            current.copy(playbackMode = mode)
        }
    }

    fun updatePostActionNotification(enabled: Boolean) {
        updateSettings { current ->
            prefs.edit().putBoolean(KEY_POST_ACTION_NOTIFICATION, enabled).apply()
            current.copy(postActionNotification = enabled)
        }
    }

    fun updateEnrichArtwork(enabled: Boolean) {
        updateSettings { current ->
            prefs.edit().putBoolean(KEY_ENRICH_ARTWORK, enabled).apply()
            current.copy(enrichArtwork = enabled)
        }
    }

    fun updateDedupeWindowMinutes(minutes: Int) {
        val sanitized = minutes.coerceAtLeast(0)
        updateSettings { current ->
            prefs.edit().putInt(KEY_DEDUPE_WINDOW_MINUTES, sanitized).apply()
            current.copy(dedupeWindowMinutes = sanitized)
        }
    }

    fun updateAutoDismissNotificationOnPlay(enabled: Boolean) {
        updateSettings { current ->
            prefs.edit().putBoolean(KEY_AUTO_DISMISS_ON_PLAY, enabled).apply()
            current.copy(autoDismissNotificationOnPlay = enabled)
        }
    }

    private inline fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            _settingsFlow.value = transform(_settingsFlow.value)
        }
    }

    private fun readSettings(): AppSettings {
        val modeName = prefs.getString(KEY_PLAYBACK_MODE, PlaybackMode.AUTO_PLAY.name)
        val mode = modeName?.let { name ->
            PlaybackMode.entries.firstOrNull { it.name == name }
        } ?: PlaybackMode.AUTO_PLAY

        return AppSettings(
            playbackMode = mode,
            postActionNotification = prefs.getBoolean(KEY_POST_ACTION_NOTIFICATION, true),
            enrichArtwork = prefs.getBoolean(KEY_ENRICH_ARTWORK, true),
            dedupeWindowMinutes = prefs.getInt(KEY_DEDUPE_WINDOW_MINUTES, 5).coerceAtLeast(0),
            autoDismissNotificationOnPlay = prefs.getBoolean(KEY_AUTO_DISMISS_ON_PLAY, true)
        )
    }

    companion object {
        private const val PREFS_NAME = "pixelcue_prefs"
        private const val KEY_PLAYBACK_MODE = "playback_mode"
        private const val KEY_POST_ACTION_NOTIFICATION = "post_action_notification"
        private const val KEY_ENRICH_ARTWORK = "enrich_artwork"
        private const val KEY_DEDUPE_WINDOW_MINUTES = "dedupe_window_minutes"
        private const val KEY_AUTO_DISMISS_ON_PLAY = "auto_dismiss_notification_on_play"

        @Volatile
        private var instance: PreferencesManager? = null

        fun getInstance(context: Context): PreferencesManager {
            return instance ?: synchronized(this) {
                instance ?: PreferencesManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
