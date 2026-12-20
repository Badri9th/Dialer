package com.example.data.local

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

enum class PrefixMode(val label: String) {
    COUNTRY_CODE("Country"),
    TRUNK_ZERO("Trunk 0"),
    CUSTOM("Custom"),
}

enum class RecordingSourceStrategy(val label: String) {
    AUTO("Auto"),
    VOICE_RECOGNITION("Voice Rec"),
    MIC("Mic"),
    VOICE_COMMUNICATION("Voice Comm"),
}

enum class SpeakerFallbackMode(val label: String) {
    OFF("Off"),
    IF_SILENT("If silent"),
    ALWAYS("Always"),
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
    val preferredSimId: String = PREF_SIM_ASK,
    val autoPrefixEnabled: Boolean = false,
    val prefixCountryIso: String = "IN",
    val prefixMode: PrefixMode = PrefixMode.COUNTRY_CODE,
    val customPrefix: String = "",
    val recordingSourceStrategy: RecordingSourceStrategy = RecordingSourceStrategy.AUTO,
    val speakerFallbackMode: SpeakerFallbackMode = SpeakerFallbackMode.IF_SILENT,
    val lastRecSource: String = "",
    val lastRecPeak: Int = 0,
    val lastRecTimestamp: Long = 0L,
    val lastRecWasSilent: Boolean = false,
) {
    companion object {
        const val PREF_SIM_ASK = "ASK"
    }
}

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
        val AUTO_ANSWER_DELAY_SEC = intPreferencesKey("auto_answer_delay_sec")
        val BACKGROUND_CALL_POPUP = booleanPreferencesKey("background_call_popup")
        val PREFERRED_SIM_ID = stringPreferencesKey("preferred_sim_id")
        val AUTO_PREFIX_ENABLED = booleanPreferencesKey("auto_prefix_enabled")
        val PREFIX_COUNTRY_ISO = stringPreferencesKey("prefix_country_iso")
        val PREFIX_MODE = stringPreferencesKey("prefix_mode")
        val CUSTOM_PREFIX = stringPreferencesKey("custom_prefix")
        val REC_SOURCE_STRATEGY = stringPreferencesKey("rec_source_strategy")
        val SPEAKER_FALLBACK_MODE = stringPreferencesKey("speaker_fallback_mode")
        val LAST_REC_SOURCE = stringPreferencesKey("last_rec_source")
        val LAST_REC_PEAK = intPreferencesKey("last_rec_peak")
        val LAST_REC_TIMESTAMP = androidx.datastore.preferences.core.longPreferencesKey("last_rec_timestamp")
        val LAST_REC_WAS_SILENT = booleanPreferencesKey("last_rec_was_silent")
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
            preferredSimId = prefs[Keys.PREFERRED_SIM_ID] ?: DialerSettings.PREF_SIM_ASK,
            autoPrefixEnabled = prefs[Keys.AUTO_PREFIX_ENABLED] ?: false,
            prefixCountryIso = prefs[Keys.PREFIX_COUNTRY_ISO] ?: defaultLocaleIso(),
            prefixMode = prefs[Keys.PREFIX_MODE]?.let { runCatching { PrefixMode.valueOf(it) }.getOrNull() }
                ?: PrefixMode.COUNTRY_CODE,
            customPrefix = prefs[Keys.CUSTOM_PREFIX] ?: "",
            recordingSourceStrategy = prefs[Keys.REC_SOURCE_STRATEGY]
                ?.let { runCatching { RecordingSourceStrategy.valueOf(it) }.getOrNull() }
                ?: RecordingSourceStrategy.AUTO,
            speakerFallbackMode = prefs[Keys.SPEAKER_FALLBACK_MODE]
                ?.let { runCatching { SpeakerFallbackMode.valueOf(it) }.getOrNull() }
                ?: SpeakerFallbackMode.IF_SILENT,
            lastRecSource = prefs[Keys.LAST_REC_SOURCE] ?: "",
            lastRecPeak = prefs[Keys.LAST_REC_PEAK] ?: 0,
            lastRecTimestamp = prefs[Keys.LAST_REC_TIMESTAMP] ?: 0L,
            lastRecWasSilent = prefs[Keys.LAST_REC_WAS_SILENT] ?: false,
        )
    }

    private fun defaultLocaleIso(): String {
        val code = java.util.Locale.getDefault().country.uppercase()
        return if (code.length == 2) code else "IN"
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

    suspend fun setPreferredSimId(simId: String) {
        context.dataStore.edit { it[Keys.PREFERRED_SIM_ID] = simId }
    }

    suspend fun setAutoPrefixEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PREFIX_ENABLED] = enabled }
    }

    suspend fun setPrefixCountryIso(iso: String) {
        context.dataStore.edit { it[Keys.PREFIX_COUNTRY_ISO] = iso.uppercase() }
    }

    suspend fun setPrefixMode(mode: PrefixMode) {
        context.dataStore.edit { it[Keys.PREFIX_MODE] = mode.name }
    }

    suspend fun setCustomPrefix(prefix: String) {
        context.dataStore.edit { it[Keys.CUSTOM_PREFIX] = prefix.trim() }
    }

    suspend fun setRecordingSourceStrategy(strategy: RecordingSourceStrategy) {
        context.dataStore.edit { it[Keys.REC_SOURCE_STRATEGY] = strategy.name }
    }

    suspend fun setSpeakerFallbackMode(mode: SpeakerFallbackMode) {
        context.dataStore.edit { it[Keys.SPEAKER_FALLBACK_MODE] = mode.name }
    }

    suspend fun saveLastRecordingDiagnostic(
        source: String,
        peakAmplitude: Int,
        wasSilent: Boolean,
        timestamp: Long = System.currentTimeMillis(),
    ) {
        context.dataStore.edit {
            it[Keys.LAST_REC_SOURCE] = source
            it[Keys.LAST_REC_PEAK] = peakAmplitude
            it[Keys.LAST_REC_WAS_SILENT] = wasSilent
            it[Keys.LAST_REC_TIMESTAMP] = timestamp
        }
    }
}
