package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.FacecamShape
import com.example.data.OrientationMode
import com.example.data.RecordingConfig
import com.example.data.ResolutionOption
import com.example.data.SupportedLanguages
import com.example.ui.theme.LocalClearRecColors
import com.example.ui.theme.ThemeMode

private enum class BadgeTone {
    RECOMMENDED,
    BALANCED,
    PRO,
    LIGHT
}

private data class TierOption<T>(
    val value: T,
    val title: String,
    val badge: String,
    val tone: BadgeTone,
    val description: String
)

@Composable
fun SettingsScreen(
    config: RecordingConfig,
    onSetResolution: (ResolutionOption) -> Unit,
    onSetFps: (Int) -> Unit,
    onSetBitrate: (Int) -> Unit,
    onSetUseHevc: (Boolean) -> Unit,
    onSetOrientation: (OrientationMode) -> Unit,
    onSetAudioSource: (AudioSourceMode) -> Unit,
    onSetAudioBitrate: (Int) -> Unit,
    onSetFloatingEnabled: (Boolean) -> Unit,
    onSetHideFloating: (Boolean) -> Unit,
    onSetFloatingOpacity: (Float) -> Unit,
    onSetShakeStop: (Boolean) -> Unit,
    onSetStopScreenOff: (Boolean) -> Unit,
    onSetCountdown: (Int) -> Unit,
    onSetFacecamShape: (FacecamShape) -> Unit,
    onSetWatermarkText: (String) -> Unit,
    onSetFilePrefix: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguageTag: (String) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestCamPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showPrefixDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }

    val currentLang = remember(config.languageTag) {
        SupportedLanguages.firstOrNull { it.tag == config.languageTag } ?: SupportedLanguages.first()
    }

    // Tiered options matching Low / Mid / High phone recommendations
    val resolutionOptions = remember {
        listOf(
            TierOption(
                ResolutionOption.P480, "480p (SD)", "LOW PHONE · ULTRA LIGHT", BadgeTone.LIGHT,
                "Best for 2–3 GB RAM phones, minimal heat & tiny file size."
            ),
            TierOption(
                ResolutionOption.P720, "720p (HD)", "RECOMMENDED · LOW–MID", BadgeTone.RECOMMENDED,
                "Smooth & crisp default for everyday recording without lag."
            ),
            TierOption(
                ResolutionOption.P1080, "1080p (Full HD)", "RECOMMENDED · MID–HIGH", BadgeTone.BALANCED,
                "Sharp balanced detail for tutorials, social clips & gaming."
            ),
            TierOption(
                ResolutionOption.P1440, "1440p (2K)", "PRO · HIGH PHONE", BadgeTone.PRO,
                "Maximum sharpness for flagship chipsets with plenty of storage."
            )
        )
    }

    val fpsOptions = remember {
        listOf(
            TierOption(24, "24 FPS", "LOW · BATTERY SAVER", BadgeTone.LIGHT, "Lightest load for older phones and long lectures."),
            TierOption(30, "30 FPS", "RECOMMENDED · LOW–MID", BadgeTone.RECOMMENDED, "Standard smooth playback with low CPU & battery use."),
            TierOption(60, "60 FPS", "BALANCED · MID–HIGH", BadgeTone.BALANCED, "Fluid motion ideal for games and scrolling demos."),
            TierOption(90, "90 FPS", "PRO · HIGH PHONE", BadgeTone.PRO, "Extra-smooth capture on 90Hz+ displays."),
            TierOption(120, "120 FPS", "ULTRA · FLAGSHIP", BadgeTone.PRO, "Top-tier frame rate for flagship gaming phones only.")
        )
    }

    val bitrateOptions = remember {
        listOf(
            TierOption(2, "2 Mbps", "LOW · TINY FILE", BadgeTone.LIGHT, "Best paired with 480p for minimal storage usage."),
            TierOption(4, "4 Mbps", "RECOMMENDED · LOW", BadgeTone.RECOMMENDED, "Clean small files for 480p / 720p on budget devices."),
            TierOption(8, "8 Mbps", "RECOMMENDED · MID", BadgeTone.RECOMMENDED, "Balanced crispness for 1080p @ 30 FPS."),
            TierOption(12, "12 Mbps", "BALANCED · MID–HIGH", BadgeTone.BALANCED, "Great clarity for 1080p @ 60 FPS gameplay."),
            TierOption(16, "16 Mbps", "PRO · HIGH", BadgeTone.PRO, "Rich detail for fast action & text-heavy tutorials."),
            TierOption(24, "24 Mbps", "ULTRA · FLAGSHIP", BadgeTone.PRO, "Near-lossless capture for 1440p editing workflows.")
        )
    }

    val codecOptions = remember {
        listOf(
            TierOption(false, "H.264 (AVC)", "RECOMMENDED · ALL PHONES", BadgeTone.RECOMMENDED, "Widest compatibility & smoothest hardware encoding on Low–High phones."),
            TierOption(true, "HEVC (H.265)", "PRO · MID–HIGH", BadgeTone.PRO, "Smaller file size at same quality. Best on newer chipsets.")
        )
    }

    val orientationOptions = listOf(
        TierOption(OrientationMode.AUTO, stringResource(R.string.settings_orientation_auto), "RECOMMENDED", BadgeTone.RECOMMENDED, "Matches your screen rotation when recording starts."),
        TierOption(OrientationMode.PORTRAIT, stringResource(R.string.settings_orientation_portrait), "SOCIAL · REELS", BadgeTone.BALANCED, "Locks vertical 9:16 layout for tutorials, TikTok & Shorts."),
        TierOption(OrientationMode.LANDSCAPE, stringResource(R.string.settings_orientation_landscape), "GAMING · YOUTUBE", BadgeTone.PRO, "Locks horizontal 16:9 widescreen capture.")
    )

    val audioSourceOptions = listOf(
        TierOption(AudioSourceMode.MIC, stringResource(R.string.audio_mic), "RECOMMENDED · ALL", BadgeTone.RECOMMENDED, "Captures clear voice narration on all Android versions."),
        TierOption(AudioSourceMode.INTERNAL_AND_MIC, stringResource(R.string.audio_internal_mic), "MID–HIGH · GAMING", BadgeTone.BALANCED, "Combines game/app sound with your commentary mic."),
        TierOption(AudioSourceMode.INTERNAL, stringResource(R.string.audio_internal), "CLEAN APP AUDIO", BadgeTone.BALANCED, "Records only device audio without background noise."),
        TierOption(AudioSourceMode.MUTE, stringResource(R.string.audio_mute), "LOW · SILENT", BadgeTone.LIGHT, "Zero audio overhead and smallest output size.")
    )

    val audioBitrateOptions = remember {
        listOf(
            TierOption(64, "64 kbps", "LOW · VOICE", BadgeTone.LIGHT, "Light mono-friendly bitrate for spoken notes."),
            TierOption(128, "128 kbps", "RECOMMENDED · ALL", BadgeTone.RECOMMENDED, "Crisp stereo voice & music with minimal file weight."),
            TierOption(192, "192 kbps", "BALANCED · MID–HIGH", BadgeTone.BALANCED, "Cleaner highs for gaming SFX and music playback."),
            TierOption(256, "256 kbps", "PRO · STUDIO", BadgeTone.PRO, "Maximum AAC fidelity for flagship audio editing.")
        )
    }

    val countdownOptions = remember {
        listOf(
            TierOption(0, "Off (0s)", "INSTANT", BadgeTone.LIGHT, "Starts recording immediately after system consent."),
            TierOption(3, "3 Seconds", "RECOMMENDED", BadgeTone.RECOMMENDED, "Perfect buffer to switch into your app before capture."),
            TierOption(5, "5 Seconds", "BALANCED", BadgeTone.BALANCED, "Extra time to frame games or presentations."),
            TierOption(10, "10 Seconds", "LONG PREP", BadgeTone.PRO, "Ideal for complex tutorial setups.")
        )
    }

    val facecamShapeOptions = listOf(
        TierOption(FacecamShape.CIRCLE, stringResource(R.string.settings_facecam_circle), "RECOMMENDED", BadgeTone.RECOMMENDED, "Classic compact bubble that hides less game UI."),
        TierOption(FacecamShape.ROUNDED_SQUARE, stringResource(R.string.settings_facecam_square), "WIDE VIEW", BadgeTone.BALANCED, "Shows more shoulder/frame width for face tutorials.")
    )

    val themeOptions = listOf(
        TierOption(ThemeMode.DARK, stringResource(R.string.settings_theme_dark), "RECOMMENDED · OLED", BadgeTone.RECOMMENDED, "Easy on the eyes and saves battery on AMOLED screens."),
        TierOption(ThemeMode.LIGHT, stringResource(R.string.settings_theme_light), "DAYLIGHT", BadgeTone.BALANCED, "Crisp high-contrast porcelain theme for bright outdoors."),
        TierOption(ThemeMode.SYSTEM, stringResource(R.string.settings_theme_system), "AUTO", BadgeTone.LIGHT, "Follows your phone's dark/light schedule automatically.")
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onBackground
            )

            Spacer(Modifier.height(16.dp))

            // 1. Appearance & Language
            SectionLabel(stringResource(R.string.settings_section_appearance))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Palette,
                    label = stringResource(R.string.settings_theme),
                    options = themeOptions,
                    selectedValue = config.themeMode,
                    onSelect = onSetThemeMode
                )
                SettingsDivider()
                NavRow(
                    icon = Icons.Outlined.Language,
                    title = stringResource(R.string.settings_language),
                    value = "${currentLang.flagEmoji} ${currentLang.nativeName}",
                    onClick = { showLanguageDialog = true },
                    testTag = "open_language_picker"
                )
            }

            Spacer(Modifier.height(18.dp))

            // 2. Video Engine (with Low/Mid/High recommended dropdown cards!)
            SectionLabel(stringResource(R.string.settings_section_video))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.AspectRatio,
                    label = stringResource(R.string.settings_resolution),
                    options = resolutionOptions,
                    selectedValue = config.resolution,
                    onSelect = onSetResolution,
                    testTag = "dropdown_resolution"
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Speed,
                    label = stringResource(R.string.settings_fps),
                    options = fpsOptions,
                    selectedValue = config.fps,
                    onSelect = onSetFps,
                    testTag = "dropdown_fps"
                )
                SettingsDivider()
                val nearestBitrate = bitrateOptions.minByOrNull { kotlin.math.abs(it.value - config.bitrateMbps) }?.value ?: 8
                RecommendedDropdownCard(
                    icon = Icons.Outlined.HighQuality,
                    label = stringResource(R.string.settings_bitrate),
                    options = bitrateOptions,
                    selectedValue = nearestBitrate,
                    overrideTitle = "${config.bitrateMbps} Mbps",
                    onSelect = onSetBitrate,
                    testTag = "dropdown_bitrate"
                )
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                    Slider(
                        value = config.bitrateMbps.toFloat(),
                        onValueChange = { onSetBitrate(it.toInt()) },
                        valueRange = 2f..32f
                    )
                }
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Memory,
                    label = stringResource(R.string.settings_codec),
                    options = codecOptions,
                    selectedValue = config.useHevc,
                    onSelect = onSetUseHevc
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.ScreenRotation,
                    label = stringResource(R.string.settings_orientation),
                    options = orientationOptions,
                    selectedValue = config.orientation,
                    onSelect = onSetOrientation
                )
            }

            Spacer(Modifier.height(18.dp))

            // 3. Audio
            SectionLabel(stringResource(R.string.settings_section_audio))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.GraphicEq,
                    label = stringResource(R.string.settings_audio_source),
                    options = audioSourceOptions,
                    selectedValue = config.audioSource,
                    onSelect = onSetAudioSource
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.HighQuality,
                    label = stringResource(R.string.settings_audio_bitrate),
                    options = audioBitrateOptions,
                    selectedValue = config.audioBitrateKbps,
                    onSelect = onSetAudioBitrate
                )
            }

            Spacer(Modifier.height(18.dp))

            // 4. Floating & Controls
            SectionLabel(stringResource(R.string.settings_section_controls))
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_floating_btn),
                    checked = config.floatingEnabled,
                    onCheckedChange = onSetFloatingEnabled
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_hide_floating),
                    checked = config.hideFloatingWhileRecording,
                    onCheckedChange = onSetHideFloating
                )
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.settings_floating_opacity), style = MaterialTheme.typography.titleMedium)
                        Text("${(config.floatingOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = cs.secondary)
                    }
                    Slider(
                        value = config.floatingOpacity,
                        onValueChange = onSetFloatingOpacity,
                        valueRange = 0.35f..1f
                    )
                }
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_shake_stop),
                    checked = config.shakeToStop,
                    onCheckedChange = onSetShakeStop
                )
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_stop_screen_off),
                    checked = config.stopOnScreenOff,
                    onCheckedChange = onSetStopScreenOff
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Timer,
                    label = stringResource(R.string.settings_countdown),
                    options = countdownOptions,
                    selectedValue = config.countdownSec,
                    onSelect = onSetCountdown
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Videocam,
                    label = stringResource(R.string.settings_facecam_shape),
                    options = facecamShapeOptions,
                    selectedValue = config.facecamShape,
                    onSelect = onSetFacecamShape
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_watermark_text),
                    value = config.watermarkText,
                    onClick = { showWatermarkDialog = true }
                )
            }

            Spacer(Modifier.height(18.dp))

            // 5. Storage & Permissions
            SectionLabel(stringResource(R.string.settings_section_storage))
            SettingsCard {
                NavRow(
                    icon = Icons.Outlined.Security,
                    title = stringResource(R.string.settings_permissions),
                    value = "",
                    onClick = { showPermissionsDialog = true },
                    testTag = "open_permissions_dialog"
                )
                SettingsDivider()
                NavRow(
                    title = stringResource(R.string.settings_file_prefix),
                    value = config.filePrefix,
                    onClick = { showPrefixDialog = true }
                )
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.settings_save_folder), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentTag = config.languageTag,
            onSelect = {
                onSetLanguageTag(it)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showPermissionsDialog) {
        PermissionsHealthDialog(
            onDismiss = { showPermissionsDialog = false },
            onRequestOverlay = {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                ctx.startActivity(intent)
            },
            onRequestMic = onRequestMicPermission,
            onRequestCam = onRequestCamPermission,
            onRequestNotif = onRequestNotifPermission,
            onOpenAppInfo = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                ctx.startActivity(intent)
            }
        )
    }

    if (showPrefixDialog) {
        SimpleTextEditDialog(
            title = stringResource(R.string.settings_file_prefix),
            initial = config.filePrefix,
            onSave = {
                onSetFilePrefix(it)
                showPrefixDialog = false
            },
            onDismiss = { showPrefixDialog = false }
        )
    }

    if (showWatermarkDialog) {
        SimpleTextEditDialog(
            title = stringResource(R.string.settings_watermark_text),
            initial = config.watermarkText,
            onSave = {
                onSetWatermarkText(it)
                showWatermarkDialog = false
            },
            onDismiss = { showWatermarkDialog = false }
        )
    }
}

/**
 * Expandable selector card styled with crisp bordered recommendation badges
 * (LOW / MID / HIGH / RECOMMENDED / BALANCED / PRO) + helpful 1-line guidance.
 */
@Composable
private fun <T> RecommendedDropdownCard(
    icon: ImageVector,
    label: String,
    options: List<TierOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    overrideTitle: String? = null,
    testTag: String? = null
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    var expanded by remember { mutableStateOf(false) }
    val selectedOption = options.firstOrNull { it.value == selectedValue } ?: options.first()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
        )

        // Trigger Header Card
        Surface(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceVariant.copy(alpha = if (extra.isDark) 0.72f else 0.85f),
            border = BorderStroke(1.dp, if (expanded) cs.secondary.copy(alpha = 0.7f) else extra.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .let { if (testTag != null) it.testTag(testTag) else it }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = cs.secondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = overrideTitle ?: selectedOption.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Spacer(Modifier.width(8.dp))
                RecommendationPill(text = selectedOption.badge, tone = selectedOption.tone, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant
                )
            }
        }

        // Expandable Option List Cards
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (extra.isDark) cs.background.copy(alpha = 0.65f) else Color.White,
                border = BorderStroke(1.dp, extra.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { opt ->
                        val isSelected = opt.value == selectedValue
                        Surface(
                            onClick = {
                                onSelect(opt.value)
                                expanded = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) cs.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                            border = if (isSelected) BorderStroke(1.dp, cs.secondary.copy(alpha = 0.5f)) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = opt.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurface
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = cs.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                RecommendationPill(text = opt.badge, tone = opt.tone)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = opt.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationPill(text: String, tone: BadgeTone, modifier: Modifier = Modifier) {
    val extra = LocalClearRecColors.current
    val accent = when (tone) {
        BadgeTone.RECOMMENDED -> if (extra.isDark) Color(0xFF34D399) else Color(0xFF059669)
        BadgeTone.BALANCED -> if (extra.isDark) Color(0xFF22D3EE) else Color(0xFF0891B2)
        BadgeTone.PRO -> if (extra.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        BadgeTone.LIGHT -> if (extra.isDark) Color(0xFFA3E635) else Color(0xFF4D7C0F)
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = if (extra.isDark) 0.16f else 0.12f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            ),
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extra.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = LocalClearRecColors.current.borderSubtle,
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NavRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = cs.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
    }
}

@Composable
private fun LanguagePickerDialog(
    currentTag: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) SupportedLanguages
        else SupportedLanguages.filter {
            it.nativeName.contains(query, true) || it.englishName.contains(query, true) || it.tag.contains(query, true)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extra.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.settings_search_lang)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.tag }) { lang ->
                        val selected = lang.tag == currentTag
                        Surface(
                            onClick = { onSelect(lang.tag) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) cs.secondaryContainer else cs.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(lang.flagEmoji, style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lang.nativeName, style = MaterialTheme.typography.titleMedium)
                                    Text(lang.englishName, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.secondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsHealthDialog(
    onDismiss: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestCam: () -> Unit,
    onRequestNotif: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val ctx = LocalContext.current
    val overlayOk = Settings.canDrawOverlays(ctx)
    val micOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val camOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val audioRoutingOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.MODIFY_AUDIO_SETTINGS) == PackageManager.PERMISSION_GRANTED

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_permissions)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PermStatusRow(stringResource(R.string.perm_overlay), overlayOk, onRequestOverlay)
                PermStatusRow(stringResource(R.string.perm_microphone), micOk, onRequestMic)
                PermStatusRow(stringResource(R.string.perm_camera), camOk, onRequestCam)
                PermStatusRow(stringResource(R.string.perm_notifications), notifOk, onRequestNotif)
                PermStatusRow(stringResource(R.string.perm_audio_routing), audioRoutingOk, onOpenAppInfo)
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.perm_battery_unrestricted),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenAppInfo) {
                        Text(stringResource(R.string.perm_open_app_info))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun PermStatusRow(label: String, granted: Boolean, onEnable: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Text(stringResource(R.string.perm_granted), style = MaterialTheme.typography.labelSmall, color = extra.statusReady)
        } else {
            TextButton(onClick = onEnable) {
                Text(stringResource(R.string.perm_enable), color = cs.primary)
            }
        }
    }
}

@Composable
private fun SimpleTextEditDialog(
    title: String,
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }) { Text(stringResource(R.string.library_save_changes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.studio_cancel)) }
        }
    )
}
