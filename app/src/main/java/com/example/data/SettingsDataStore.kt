package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking

private val Context.clearRecDataStore: DataStore<Preferences> by preferencesDataStore(name = "clearrec_prefs")
private const val SYNC_PREFS_NAME = "clearrec_sync_prefs"
private const val SYNC_KEY_THEME = "theme_mode"
private const val SYNC_KEY_LANG = "language_tag"

class SettingsDataStore(private val context: Context) {

    private val syncPrefs by lazy {
        context.applicationContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val BITRATE = intPreferencesKey("bitrate_mbps")
        val USE_HEVC = booleanPreferencesKey("use_hevc")
        val ORIENTATION = stringPreferencesKey("orientation")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val AUDIO_BITRATE = intPreferencesKey("audio_bitrate_kbps")
        val COUNTDOWN = intPreferencesKey("countdown_sec")
        val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled")
        val HIDE_FLOATING = booleanPreferencesKey("hide_floating")
        val FLOATING_OPACITY = floatPreferencesKey("floating_opacity")
        val FACECAM_ENABLED = booleanPreferencesKey("facecam_enabled")
        val FACECAM_SHAPE = stringPreferencesKey("facecam_shape")
        val BRUSH_ENABLED = booleanPreferencesKey("brush_enabled")
        val SHAKE_STOP = booleanPreferencesKey("shake_stop")
        val STOP_SCREEN_OFF = booleanPreferencesKey("stop_screen_off")
        val WATERMARK_ENABLED = booleanPreferencesKey("watermark_enabled")
        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val FILE_PREFIX = stringPreferencesKey("file_prefix")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val ACTIVE_PRESET = stringPreferencesKey("active_preset_name")
        val SKIPPED_UPDATE_CODE = intPreferencesKey("skipped_update_version_code")
        val LAST_NOTIFIED_UPDATE_CODE = intPreferencesKey("last_notified_update_version_code")
    }

    val configFlow: Flow<RecordingConfig> = context.clearRecDataStore.data
        .map { prefs -> readConfig(prefs) }
        .onEach { cfg -> writeSyncMirror(cfg.themeMode, cfg.languageTag) }

    /**
     * Reads themeMode + languageTag synchronously in <1ms so the very first frame
     * renders in the user's chosen theme with zero Default-Theme flash.
     */
    fun readInitialConfigSync(): RecordingConfig {
        if (!syncPrefs.contains(SYNC_KEY_THEME)) {
            // One-time migration for upgrades from earlier versions without the sync mirror
            val migrated = runCatching {
                runBlocking(Dispatchers.IO) {
                    context.clearRecDataStore.data.map { readConfig(it) }.first()
                }
            }.getOrDefault(RecordingConfig())
            writeSyncMirror(migrated.themeMode, migrated.languageTag)
            return migrated
        }
        val rawTheme = syncPrefs.getString(SYNC_KEY_THEME, null)
        val theme = if (rawTheme == "SYSTEM") ThemeMode.LIGHT else enumOrDefault(rawTheme, ThemeMode.LIGHT)
        val lang = syncPrefs.getString(SYNC_KEY_LANG, null)
            ?.takeIf { it.isNotBlank() && it != "system" } ?: "en"
        return RecordingConfig(themeMode = theme, languageTag = lang)
    }

    private fun writeSyncMirror(themeMode: ThemeMode, languageTag: String) {
        val currentTheme = syncPrefs.getString(SYNC_KEY_THEME, null)
        val currentLang = syncPrefs.getString(SYNC_KEY_LANG, null)
        if (currentTheme != themeMode.name || currentLang != languageTag) {
            syncPrefs.edit()
                .putString(SYNC_KEY_THEME, themeMode.name)
                .putString(SYNC_KEY_LANG, languageTag)
                .apply()
        }
    }

    suspend fun update(transform: (RecordingConfig) -> RecordingConfig) {
        var mirrorTheme: ThemeMode? = null
        var mirrorLang: String? = null
        context.clearRecDataStore.edit { prefs ->
            val current = readConfig(prefs)
            val next = transform(current).copy(watermarkEnabled = true, watermarkText = "ClearRec") // Always locked ON & non-editable
            mirrorTheme = next.themeMode
            mirrorLang = next.languageTag
            prefs[Keys.RESOLUTION] = next.resolution.name
            prefs[Keys.FPS] = next.fps
            prefs[Keys.BITRATE] = next.bitrateMbps
            prefs[Keys.USE_HEVC] = next.useHevc
            prefs[Keys.ORIENTATION] = next.orientation.name
            prefs[Keys.AUDIO_SOURCE] = next.audioSource.name
            prefs[Keys.AUDIO_BITRATE] = next.audioBitrateKbps
            prefs[Keys.COUNTDOWN] = next.countdownSec
            prefs[Keys.FLOATING_ENABLED] = next.floatingEnabled
            prefs[Keys.HIDE_FLOATING] = next.hideFloatingWhileRecording
            prefs[Keys.FLOATING_OPACITY] = next.floatingOpacity
            prefs[Keys.FACECAM_ENABLED] = next.facecamEnabled
            prefs[Keys.FACECAM_SHAPE] = next.facecamShape.name
            prefs[Keys.BRUSH_ENABLED] = next.brushEnabled
            prefs[Keys.SHAKE_STOP] = next.shakeToStop
            prefs[Keys.STOP_SCREEN_OFF] = next.stopOnScreenOff
            prefs[Keys.WATERMARK_ENABLED] = true
            prefs[Keys.WATERMARK_TEXT] = "ClearRec"
            prefs[Keys.FILE_PREFIX] = next.filePrefix
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.LANGUAGE_TAG] = next.languageTag
            prefs[Keys.ACTIVE_PRESET] = next.activePresetName
            prefs[Keys.SKIPPED_UPDATE_CODE] = next.skippedUpdateVersionCode
            prefs[Keys.LAST_NOTIFIED_UPDATE_CODE] = next.lastNotifiedUpdateCode
        }
        val t = mirrorTheme
        val l = mirrorLang
        if (t != null && l != null) {
            writeSyncMirror(t, l)
        }
    }

    private fun readConfig(prefs: Preferences): RecordingConfig {
        val rawTheme = prefs[Keys.THEME_MODE]
        val resolvedTheme = if (rawTheme == "SYSTEM") ThemeMode.LIGHT else enumOrDefault(rawTheme, ThemeMode.LIGHT)
        return RecordingConfig(
            resolution = enumOrDefault(prefs[Keys.RESOLUTION], ResolutionOption.P1080),
            fps = prefs[Keys.FPS] ?: 60,
            bitrateMbps = prefs[Keys.BITRATE] ?: 12,
            useHevc = prefs[Keys.USE_HEVC] ?: false,
            orientation = enumOrDefault(prefs[Keys.ORIENTATION], OrientationMode.AUTO),
            audioSource = enumOrDefault(prefs[Keys.AUDIO_SOURCE], AudioSourceMode.MIC),
            audioBitrateKbps = prefs[Keys.AUDIO_BITRATE] ?: 128,
            countdownSec = prefs[Keys.COUNTDOWN] ?: 3,
            floatingEnabled = prefs[Keys.FLOATING_ENABLED] ?: true,
            hideFloatingWhileRecording = prefs[Keys.HIDE_FLOATING] ?: false,
            floatingOpacity = prefs[Keys.FLOATING_OPACITY] ?: 0.92f,
            facecamEnabled = prefs[Keys.FACECAM_ENABLED] ?: false,
            facecamShape = enumOrDefault(prefs[Keys.FACECAM_SHAPE], FacecamShape.CIRCLE),
            brushEnabled = prefs[Keys.BRUSH_ENABLED] ?: false,
            shakeToStop = prefs[Keys.SHAKE_STOP] ?: false,
            stopOnScreenOff = prefs[Keys.STOP_SCREEN_OFF] ?: true,
            watermarkEnabled = true, // Always locked ON
            watermarkText = "ClearRec", // Permanently locked brand watermark
            filePrefix = prefs[Keys.FILE_PREFIX] ?: "ClearRec",
            themeMode = resolvedTheme,
            languageTag = prefs[Keys.LANGUAGE_TAG]
                ?.takeIf { it.isNotBlank() && it != "system" } ?: "en",
            activePresetName = prefs[Keys.ACTIVE_PRESET] ?: "",
            skippedUpdateVersionCode = prefs[Keys.SKIPPED_UPDATE_CODE] ?: 0,
            lastNotifiedUpdateCode = prefs[Keys.LAST_NOTIFIED_UPDATE_CODE] ?: 0
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
