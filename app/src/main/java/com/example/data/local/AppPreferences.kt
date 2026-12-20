package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "swiftdial_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class AudioQuality(val label: String, val bitRate: Int, val sampleRate: Int) {
    STANDARD("Standard · 64 kbps", 64_000, 32_000),
    HIGH("HD · 128 kbps", 128_000, 44_100),
}

data class DialerSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoRecordAllCalls: Boolean = false,
    val dtmfKeypadTones: Boolean = true,
    val hapticFeedback: Boolean = true,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val dynamicColor: Boolean = false,
    val dismissPermissionBanner: Boolean = false,
    val updateVersionJsonUrl: String = "",
    val autoCheckUpdatesOnLaunch: Boolean = true,
    val autoAnswerEnabled: Boolean = false,
    val autoAnswerDelaySeconds: Int = 3,
    val backgroundCallPopupEnabled: Boolean = true,
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_RECORD_ALL = booleanPreferencesKey("auto_record_all")
        val DTMF_TONES = booleanPreferencesKey("dtmf_tones")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DISMISS_PERMISSION_BANNER = booleanPreferencesKey("dismiss_permission_banner")
        val UPDATE_VERSION_JSON_URL = stringPreferencesKey("update_version_json_url")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val AUTO_ANSWER_ENABLED = booleanPreferencesKey("auto_answer_enabled")
        val AUTO_ANSWER_DELAY_SEC = androidx.datastore.preferences.core.intPreferencesKey("auto_answer_delay_sec")
        val BACKGROUND_CALL_POPUP = booleanPreferencesKey("background_call_popup")
    }

    val settingsFlow: Flow<DialerSettings> = context.dataStore.data.map { prefs ->
        DialerSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            autoRecordAllCalls = prefs[Keys.AUTO_RECORD_ALL] ?: false,
            dtmfKeypadTones = prefs[Keys.DTMF_TONES] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
                ?: AudioQuality.HIGH,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            dismissPermissionBanner = prefs[Keys.DISMISS_PERMISSION_BANNER] ?: false,
            updateVersionJsonUrl = prefs[Keys.UPDATE_VERSION_JSON_URL] ?: "",
            autoCheckUpdatesOnLaunch = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            autoAnswerEnabled = prefs[Keys.AUTO_ANSWER_ENABLED] ?: false,
            autoAnswerDelaySeconds = prefs[Keys.AUTO_ANSWER_DELAY_SEC] ?: 3,
            backgroundCallPopupEnabled = prefs[Keys.BACKGROUND_CALL_POPUP] ?: true,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoRecordAllCalls(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RECORD_ALL] = enabled }
    }

    suspend fun setDtmfKeypadTones(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DTMF_TONES] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDismissPermissionBanner(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.DISMISS_PERMISSION_BANNER] = dismissed }
    }

    suspend fun setUpdateVersionJsonUrl(url: String) {
        context.dataStore.edit { it[Keys.UPDATE_VERSION_JSON_URL] = url.trim() }
    }

    suspend fun setAutoCheckUpdatesOnLaunch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setAutoAnswerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_ANSWER_ENABLED] = enabled }
    }

    suspend fun setAutoAnswerDelaySeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.AUTO_ANSWER_DELAY_SEC] = seconds.coerceIn(0, 10) }
    }

    suspend fun setBackgroundCallPopupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_CALL_POPUP] = enabled }
    }
}
