package com.example.data

import android.net.Uri
import com.example.ui.theme.ThemeMode
import java.util.Locale

enum class AudioSourceMode {
    INTERNAL_AND_MIC,
    INTERNAL,
    MIC,
    MUTE
}

enum class OrientationMode {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class FacecamShape {
    CIRCLE,
    ROUNDED_SQUARE
}

enum class ResolutionOption(val shortSide: Int, val label: String) {
    P480(480, "480p"),
    P720(720, "720p"),
    P1080(1080, "1080p"),
    P1440(1440, "1440p")
}

enum class PhoneTierBadge(val label: String) {
    LOW_RECOMMENDED("RECOMMENDED · LOW"),
    MID_RECOMMENDED("RECOMMENDED · MID"),
    HIGH_PRO("PRO · HIGH"),
    BALANCED("BALANCED"),
    FAST("ULTRA LIGHT"),
    BATTERY_SAVER("BATTERY SAVER"),
    PRO_QUALITY("HIGH QUALITY")
}

enum class QualityPreset(
    val resolution: ResolutionOption,
    val fps: Int,
    val bitrateMbps: Int
) {
    ECO_480(ResolutionOption.P480, 24, 2),
    COMPACT(ResolutionOption.P720, 30, 4),
    STANDARD(ResolutionOption.P1080, 30, 8),
    GAME_60(ResolutionOption.P1080, 60, 14),
    ULTRA(ResolutionOption.P1440, 60, 20)
}

enum class MediaKind {
    VIDEO,
    SCREENSHOT,
    GIF,
    AUDIO
}

enum class SortOrder {
    NEWEST,
    LARGEST,
    DURATION,
    NAME
}

enum class ToolType {
    TRIM,
    GIF,
    COMPRESS,
    EXTRACT_AUDIO,
    EXTRACT_FRAME
}

data class RecordingConfig(
    val resolution: ResolutionOption = ResolutionOption.P1080,
    val fps: Int = 60,
    val bitrateMbps: Int = 12,
    val useHevc: Boolean = false,
    val orientation: OrientationMode = OrientationMode.AUTO,
    val audioSource: AudioSourceMode = AudioSourceMode.MIC,
    val audioBitrateKbps: Int = 128,
    val countdownSec: Int = 3,
    val floatingEnabled: Boolean = true,
    val hideFloatingWhileRecording: Boolean = false,
    val floatingOpacity: Float = 0.92f,
    val facecamEnabled: Boolean = false,
    val facecamShape: FacecamShape = FacecamShape.CIRCLE,
    val brushEnabled: Boolean = false,
    val shakeToStop: Boolean = false,
    val stopOnScreenOff: Boolean = true,
    val watermarkEnabled: Boolean = true,
    val watermarkText: String = "ClearRec",
    val filePrefix: String = "ClearRec",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val languageTag: String = "system",
    val activePresetName: String = "",
    val skippedUpdateVersionCode: Int = 0,
    val lastNotifiedUpdateCode: Int = 0
)

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val kind: MediaKind,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val isFavorite: Boolean = false,
    val trashedAtMs: Long? = null
)

sealed interface RecordingSessionState {
    data object Idle : RecordingSessionState
    data class Countdown(val remainingSec: Int) : RecordingSessionState
    data class Recording(
        val elapsedMs: Long = 0L,
        val isPaused: Boolean = false,
        val estimatedBytes: Long = 0L,
        val isBrushOpen: Boolean = false,
        val isFacecamOpen: Boolean = false
    ) : RecordingSessionState
    data object Saving : RecordingSessionState
    data class Completed(val uri: Uri?, val name: String, val durationMs: Long) : RecordingSessionState
    data class Error(val message: String) : RecordingSessionState
}

data class ToolJobState(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val activeTool: ToolType? = null,
    val outputUri: Uri? = null,
    val outputName: String? = null,
    val errorMessage: String? = null
)

data class AppLanguage(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val flagEmoji: String
)

val SupportedLanguages: List<AppLanguage> = listOf(
    AppLanguage("system", "System Default", "Device Default", "🌐"),
    AppLanguage("en", "English", "English", "🇺🇸"),
    AppLanguage("my", "မြန်မာ", "Burmese (Myanmar)", "🇲🇲"),
    AppLanguage("zh-CN", "中文 (简体)", "Chinese (Simplified)", "🇨🇳"),
    AppLanguage("ja", "日本語", "Japanese", "🇯🇵"),
    AppLanguage("ko", "한국어", "Korean", "🇰🇷"),
    AppLanguage("th", "ไทย", "Thai", "🇹🇭"),
    AppLanguage("vi", "Tiếng Việt", "Vietnamese", "🇻🇳"),
    AppLanguage("in", "Bahasa Indonesia", "Indonesian", "🇮🇩"),
    AppLanguage("ms", "Bahasa Melayu", "Malay", "🇲🇾"),
    AppLanguage("hi", "हिन्दी", "Hindi", "🇮🇳"),
    AppLanguage("es", "Español", "Spanish", "🇪🇸"),
    AppLanguage("fr", "Français", "French", "🇫🇷"),
    AppLanguage("de", "Deutsch", "German", "🇩🇪"),
    AppLanguage("pt", "Português", "Portuguese", "🇧🇷"),
    AppLanguage("ru", "Русский", "Russian", "🇷🇺"),
    AppLanguage("ar", "العربية", "Arabic (RTL)", "🇸🇦"),
)

object FormatUtils {
    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDimensions(width: Int, height: Int): String {
        return if (width > 0 && height > 0) "${width}×${height}" else ""
    }
}
