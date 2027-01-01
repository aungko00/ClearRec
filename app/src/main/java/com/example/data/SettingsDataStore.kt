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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clearRecDataStore: DataStore<Preferences> by preferencesDataStore(name = "clearrec_prefs")

class SettingsDataStore(private val context: Context) {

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
        val GITHUB_UPDATE_TOKEN = stringPreferencesKey("github_update_token")
    }

    val configFlow: Flow<RecordingConfig> = context.clearRecDataStore.data.map { prefs ->
        RecordingConfig(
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
            watermarkEnabled = prefs[Keys.WATERMARK_ENABLED] ?: false,
            watermarkText = prefs[Keys.WATERMARK_TEXT] ?: "ClearRec",
            filePrefix = prefs[Keys.FILE_PREFIX] ?: "ClearRec",
            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.DARK),
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "system",
            githubUpdateToken = prefs[Keys.GITHUB_UPDATE_TOKEN] ?: ""
        )
    }

    suspend fun update(transform: (RecordingConfig) -> RecordingConfig) {
        context.clearRecDataStore.edit { prefs ->
            val current = RecordingConfig(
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
                watermarkEnabled = prefs[Keys.WATERMARK_ENABLED] ?: false,
                watermarkText = prefs[Keys.WATERMARK_TEXT] ?: "ClearRec",
                filePrefix = prefs[Keys.FILE_PREFIX] ?: "ClearRec",
                themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.DARK),
                languageTag = prefs[Keys.LANGUAGE_TAG] ?: "system",
                githubUpdateToken = prefs[Keys.GITHUB_UPDATE_TOKEN] ?: ""
            )
            val next = transform(current)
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
            prefs[Keys.WATERMARK_ENABLED] = next.watermarkEnabled
            prefs[Keys.WATERMARK_TEXT] = next.watermarkText
            prefs[Keys.FILE_PREFIX] = next.filePrefix
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.LANGUAGE_TAG] = next.languageTag
            prefs[Keys.GITHUB_UPDATE_TOKEN] = next.githubUpdateToken
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
