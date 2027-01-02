package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.FacecamShape
import com.example.data.OrientationMode
import com.example.data.RecordingConfig
import com.example.data.ResolutionOption
import com.example.data.SupportedLanguages
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.hoverInteractive
import com.example.ui.theme.LocalClearRecColors
import com.example.ui.theme.ThemeMode
import com.example.util.UpdateInfo
import com.example.util.UpdateState
import com.example.util.safeStartActivity
import java.io.File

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
    updateState: UpdateState = UpdateState.Idle,
    onCheckUpdates: () -> Unit = {},
    onDownloadInstallUpdate: (UpdateInfo) -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onSkipUpdateVersion: (Int) -> Unit = {},
    onInstallDownloadedApk: (File) -> Unit = {},
    onResetUpdateState: () -> Unit = {},
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val pulseAlphaState: State<Float>? = if (isActive) {
        val badgePulse = rememberInfiniteTransition(label = "badgePulse")
        badgePulse.animateFloat(
            initialValue = 0.56f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "badgePulseAlpha"
        )
    } else {
        null
    }

    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showPrefixDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    // Memoized localized Low / Mid / High phone recommendation options (rebuilt only when language changes)
    val resolutionOptions = remember(ctx) {
        listOf(
            TierOption(ResolutionOption.P480, "480p (SD)", ctx.getString(R.string.badge_low_light), BadgeTone.LIGHT, ctx.getString(R.string.desc_res_480)),
            TierOption(ResolutionOption.P720, "720p (HD)", ctx.getString(R.string.badge_rec_low_mid), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_res_720)),
            TierOption(ResolutionOption.P1080, "1080p (Full HD)", ctx.getString(R.string.badge_rec_mid_high), BadgeTone.BALANCED, ctx.getString(R.string.desc_res_1080)),
            TierOption(ResolutionOption.P1440, "1440p (2K)", ctx.getString(R.string.badge_pro_high), BadgeTone.PRO, ctx.getString(R.string.desc_res_1440))
        )
    }

    val fpsOptions = remember(ctx) {
        listOf(
            TierOption(24, "24 FPS", ctx.getString(R.string.badge_low_battery), BadgeTone.LIGHT, ctx.getString(R.string.desc_fps_24)),
            TierOption(30, "30 FPS", ctx.getString(R.string.badge_rec_low_mid), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_fps_30)),
            TierOption(60, "60 FPS", ctx.getString(R.string.badge_bal_mid_high), BadgeTone.BALANCED, ctx.getString(R.string.desc_fps_60)),
            TierOption(90, "90 FPS", ctx.getString(R.string.badge_pro_high), BadgeTone.PRO, ctx.getString(R.string.desc_fps_90)),
            TierOption(120, "120 FPS", ctx.getString(R.string.badge_ultra_flagship), BadgeTone.PRO, ctx.getString(R.string.desc_fps_120))
        )
    }

    val bitrateOptions = remember(ctx) {
        listOf(
            TierOption(2, "2 Mbps", ctx.getString(R.string.badge_low_tiny), BadgeTone.LIGHT, ctx.getString(R.string.desc_br_2)),
            TierOption(4, "4 Mbps", ctx.getString(R.string.badge_rec_low), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_br_4)),
            TierOption(8, "8 Mbps", ctx.getString(R.string.badge_rec_mid), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_br_8)),
            TierOption(12, "12 Mbps", ctx.getString(R.string.badge_bal_mid_high), BadgeTone.BALANCED, ctx.getString(R.string.desc_br_12)),
            TierOption(16, "16 Mbps", ctx.getString(R.string.badge_pro_high), BadgeTone.PRO, ctx.getString(R.string.desc_br_16)),
            TierOption(24, "24 Mbps", ctx.getString(R.string.badge_ultra_flagship), BadgeTone.PRO, ctx.getString(R.string.desc_br_24))
        )
    }

    val codecOptions = remember(ctx) {
        listOf(
            TierOption(false, "H.264 (AVC)", ctx.getString(R.string.badge_rec_all), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_codec_h264)),
            TierOption(true, "HEVC (H.265)", ctx.getString(R.string.badge_pro_mid_high), BadgeTone.PRO, ctx.getString(R.string.desc_codec_hevc))
        )
    }

    val orientationOptions = remember(ctx) {
        listOf(
            TierOption(OrientationMode.AUTO, ctx.getString(R.string.settings_orientation_auto), ctx.getString(R.string.badge_rec), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_ori_auto)),
            TierOption(OrientationMode.PORTRAIT, ctx.getString(R.string.settings_orientation_portrait), ctx.getString(R.string.badge_social_reels), BadgeTone.BALANCED, ctx.getString(R.string.desc_ori_portrait)),
            TierOption(OrientationMode.LANDSCAPE, ctx.getString(R.string.settings_orientation_landscape), ctx.getString(R.string.badge_gaming_wide), BadgeTone.PRO, ctx.getString(R.string.desc_ori_landscape))
        )
    }

    val audioSourceOptions = remember(ctx) {
        listOf(
            TierOption(AudioSourceMode.MIC, ctx.getString(R.string.audio_mic), ctx.getString(R.string.badge_rec_all), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_audio_mic)),
            TierOption(AudioSourceMode.INTERNAL_AND_MIC, ctx.getString(R.string.audio_internal_mic), ctx.getString(R.string.badge_mid_high_game), BadgeTone.BALANCED, ctx.getString(R.string.desc_audio_both)),
            TierOption(AudioSourceMode.INTERNAL, ctx.getString(R.string.audio_internal), ctx.getString(R.string.badge_clean_audio), BadgeTone.BALANCED, ctx.getString(R.string.desc_audio_internal)),
            TierOption(AudioSourceMode.MUTE, ctx.getString(R.string.audio_mute), ctx.getString(R.string.badge_low_silent), BadgeTone.LIGHT, ctx.getString(R.string.desc_audio_mute))
        )
    }

    val audioBitrateOptions = remember(ctx) {
        listOf(
            TierOption(64, "64 kbps", ctx.getString(R.string.badge_low_voice), BadgeTone.LIGHT, ctx.getString(R.string.desc_ab_64)),
            TierOption(128, "128 kbps", ctx.getString(R.string.badge_rec_all), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_ab_128)),
            TierOption(192, "192 kbps", ctx.getString(R.string.badge_bal_mid_high), BadgeTone.BALANCED, ctx.getString(R.string.desc_ab_192)),
            TierOption(256, "256 kbps", ctx.getString(R.string.badge_pro_studio), BadgeTone.PRO, ctx.getString(R.string.desc_ab_256))
        )
    }

    val countdownOptions = remember(ctx) {
        listOf(
            TierOption(0, ctx.getString(R.string.state_off) + " (0s)", ctx.getString(R.string.badge_instant), BadgeTone.LIGHT, ctx.getString(R.string.desc_cd_0)),
            TierOption(3, "3s", ctx.getString(R.string.badge_rec), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_cd_3)),
            TierOption(5, "5s", ctx.getString(R.string.badge_balanced), BadgeTone.BALANCED, ctx.getString(R.string.desc_cd_5)),
            TierOption(10, "10s", ctx.getString(R.string.badge_long_prep), BadgeTone.PRO, ctx.getString(R.string.desc_cd_10))
        )
    }

    val facecamShapeOptions = remember(ctx) {
        listOf(
            TierOption(FacecamShape.CIRCLE, ctx.getString(R.string.settings_facecam_circle), ctx.getString(R.string.badge_rec), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_fc_circle)),
            TierOption(FacecamShape.ROUNDED_SQUARE, ctx.getString(R.string.settings_facecam_square), ctx.getString(R.string.badge_wide_view), BadgeTone.BALANCED, ctx.getString(R.string.desc_fc_square))
        )
    }

    val themeOptions = remember(ctx) {
        listOf(
            TierOption(ThemeMode.LIGHT, ctx.getString(R.string.settings_theme_light), ctx.getString(R.string.badge_daylight), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_theme_light)),
            TierOption(ThemeMode.DARK, ctx.getString(R.string.settings_theme_dark), ctx.getString(R.string.badge_rec_oled), BadgeTone.PRO, ctx.getString(R.string.desc_theme_dark)),
            TierOption(ThemeMode.OCEAN_BLUE, ctx.getString(R.string.settings_theme_ocean), ctx.getString(R.string.badge_ocean), BadgeTone.BALANCED, ctx.getString(R.string.desc_theme_ocean)),
            TierOption(ThemeMode.SOFT_SAGE, ctx.getString(R.string.settings_theme_sage), ctx.getString(R.string.badge_sage), BadgeTone.LIGHT, ctx.getString(R.string.desc_theme_sage)),
            TierOption(ThemeMode.LIGHT_MINT, ctx.getString(R.string.settings_theme_mint), ctx.getString(R.string.badge_mint), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_theme_mint)),
            TierOption(ThemeMode.DARK_MINT, ctx.getString(R.string.settings_theme_dark_mint), ctx.getString(R.string.badge_dark_mint), BadgeTone.RECOMMENDED, ctx.getString(R.string.desc_theme_dark_mint))
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onBackground
                )
                Spacer(Modifier.height(16.dp))
            }
        }
        item(key = "appearance") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {

            // 1. Appearance & Language
            SectionLabel(stringResource(R.string.settings_section_appearance))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Palette,
                    label = stringResource(R.string.settings_theme),
                    options = themeOptions,
                    selectedValue = config.themeMode,
                    onSelect = onSetThemeMode,
                    pulseAlphaState = pulseAlphaState
                )
                SettingsDivider()
                LanguageDropdownCard(
                    icon = Icons.Outlined.Language,
                    label = stringResource(R.string.settings_language),
                    selectedTag = config.languageTag,
                    onSelect = onSetLanguageTag,
                    pulseAlphaState = pulseAlphaState,
                    testTag = "dropdown_language"
                )
            }

            Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "video") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            // 2. Video Engine (with Low/Mid/High recommended dropdown cards!)
            SectionLabel(stringResource(R.string.settings_section_video))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.AspectRatio,
                    label = stringResource(R.string.settings_resolution),
                    options = resolutionOptions,
                    selectedValue = config.resolution,
                    onSelect = onSetResolution,
                    pulseAlphaState = pulseAlphaState,
                    testTag = "dropdown_resolution"
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Speed,
                    label = stringResource(R.string.settings_fps),
                    options = fpsOptions,
                    selectedValue = config.fps,
                    onSelect = onSetFps,
                    pulseAlphaState = pulseAlphaState,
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
                    pulseAlphaState = pulseAlphaState,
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
                    onSelect = onSetUseHevc,
                    pulseAlphaState = pulseAlphaState
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.ScreenRotation,
                    label = stringResource(R.string.settings_orientation),
                    options = orientationOptions,
                    selectedValue = config.orientation,
                    onSelect = onSetOrientation,
                    pulseAlphaState = pulseAlphaState
                )
            }

            Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "audio") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            // 3. Audio
            SectionLabel(stringResource(R.string.settings_section_audio))
            SettingsCard {
                RecommendedDropdownCard(
                    icon = Icons.Outlined.GraphicEq,
                    label = stringResource(R.string.settings_audio_source),
                    options = audioSourceOptions,
                    selectedValue = config.audioSource,
                    onSelect = onSetAudioSource,
                    pulseAlphaState = pulseAlphaState
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.HighQuality,
                    label = stringResource(R.string.settings_audio_bitrate),
                    options = audioBitrateOptions,
                    selectedValue = config.audioBitrateKbps,
                    onSelect = onSetAudioBitrate,
                    pulseAlphaState = pulseAlphaState
                )
            }

            Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "controls") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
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
                    onSelect = onSetCountdown,
                    pulseAlphaState = pulseAlphaState
                )
                SettingsDivider()
                RecommendedDropdownCard(
                    icon = Icons.Outlined.Videocam,
                    label = stringResource(R.string.settings_facecam_shape),
                    options = facecamShapeOptions,
                    selectedValue = config.facecamShape,
                    onSelect = onSetFacecamShape,
                    pulseAlphaState = pulseAlphaState
                )
                SettingsDivider()
                LockedInfoRow(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.settings_watermark_text),
                    value = "ClearRec · ${stringResource(R.string.state_on_locked)}"
                )
            }

            Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "storage") {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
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
                val updateSummary = when (updateState) {
                    is UpdateState.UpdateAvailable -> "${stringResource(R.string.update_badge_new)} · v${updateState.info.versionName}"
                    is UpdateState.Checking -> stringResource(R.string.update_checking)
                    is UpdateState.Downloading -> "${(updateState.progress * 100f).toInt()}%"
                    else -> "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                }
                NavRow(
                    icon = Icons.Outlined.SystemUpdate,
                    title = stringResource(R.string.update_title),
                    value = updateSummary,
                    onClick = {
                        showUpdateDialog = true
                        if (updateState is UpdateState.Idle) {
                            onCheckUpdates()
                        }
                    },
                    testTag = "open_app_update_dialog"
                )
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.settings_save_folder), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "ClearRec v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · MediaStore",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_about))
            SettingsCard {
                NavRow(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.settings_about_title),
                    value = "v${BuildConfig.VERSION_NAME}",
                    onClick = { showAboutDialog = true },
                    testTag = "open_about_dialog"
                )
            }

            Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showPermissionsDialog) {
        PermissionsHealthDialog(
            onDismiss = { showPermissionsDialog = false },
            onRequestOverlay = {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                ctx.safeStartActivity(intent)
            },
            onRequestMic = onRequestMicPermission,
            onRequestCam = onRequestCamPermission,
            onRequestNotif = onRequestNotifPermission,
            onOpenAppInfo = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                ctx.safeStartActivity(intent)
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

    if (showUpdateDialog) {
        AppUpdateDialog(
            state = updateState,
            onCheck = onCheckUpdates,
            onDownloadInstall = onDownloadInstallUpdate,
            onCancelDownload = onCancelUpdateDownload,
            onSkipVersion = { code ->
                onSkipUpdateVersion(code)
                showUpdateDialog = false
            },
            onInstallNow = onInstallDownloadedApk,
            onDismiss = {
                showUpdateDialog = false
                if (updateState !is UpdateState.UpdateAvailable) {
                    onResetUpdateState()
                }
            }
        )
    }

    if (showAboutDialog) {
        AboutAppDialog(
            onDismiss = { showAboutDialog = false },
            onOpenGitHub = {
                val repo = BuildConfig.GITHUB_REPO.ifBlank { "aungko00/ClearRec" }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$repo"))
                ctx.safeStartActivity(intent)
            }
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
    pulseAlphaState: State<Float>? = null,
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
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = cs.onSurface.copy(alpha = 0.80f),
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
        )

        // Trigger Header Card
        val triggerInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = { expanded = !expanded },
            interactionSource = triggerInteraction,
            shape = RoundedCornerShape(10.dp),
            color = cs.surfaceVariant,
            border = BorderStroke(1.2.dp, if (expanded) cs.primary else extra.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .hoverInteractive(triggerInteraction, cornerRadius = 10.dp, hoverBorderColor = cs.secondary)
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
                RecommendationPill(
                    text = selectedOption.badge,
                    tone = selectedOption.tone,
                    pulseAlphaState = pulseAlphaState,
                    modifier = Modifier.weight(1f, fill = false)
                )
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
                color = if (extra.isDark) cs.surface else Color.White,
                border = BorderStroke(1.2.dp, extra.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { opt ->
                        val isSelected = opt.value == selectedValue
                        val optInteraction = remember(opt.value) { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                onSelect(opt.value)
                                expanded = false
                            },
                            interactionSource = optInteraction,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) cs.secondaryContainer else cs.surfaceVariant.copy(alpha = if (extra.isDark) 0.45f else 0.35f),
                            border = BorderStroke(
                                if (isSelected) 1.2.dp else 0.75.dp,
                                if (isSelected) cs.secondary else extra.borderSubtle.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .hoverInteractive(optInteraction, cornerRadius = 12.dp, hoverBorderColor = cs.secondary, hoverScale = 1.008f)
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
                                        color = if (isSelected) cs.onSecondaryContainer else cs.onSurface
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
                                RecommendationPill(
                                    text = opt.badge,
                                    tone = opt.tone,
                                    pulseAlphaState = pulseAlphaState
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = opt.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) cs.onSecondaryContainer.copy(alpha = 0.90f) else cs.onSurface.copy(alpha = 0.86f)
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
private fun RecommendationPill(
    text: String,
    tone: BadgeTone,
    pulseAlphaState: State<Float>? = null,
    modifier: Modifier = Modifier
) {
    val extra = LocalClearRecColors.current
    val accent = when (tone) {
        BadgeTone.RECOMMENDED -> if (extra.isDark) Color(0xFF00F59B) else Color(0xFF009955)
        BadgeTone.BALANCED -> if (extra.isDark) Color(0xFF38E8FF) else Color(0xFF0077CC)
        BadgeTone.PRO -> if (extra.isDark) Color(0xFFFFD633) else Color(0xFFD97706)
        BadgeTone.LIGHT -> if (extra.isDark) Color(0xFFB8FF4D) else Color(0xFF4D9400)
    }
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = accent.copy(alpha = if (extra.isDark) 0.24f else 0.16f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = if (extra.isDark) 0.88f else 0.78f)),
        modifier = modifier.graphicsLayer {
            alpha = pulseAlphaState?.value ?: 1f
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp
            ),
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surface,
        border = BorderStroke(1.2.dp, extra.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = LocalClearRecColors.current.borderSubtle.copy(alpha = 0.72f),
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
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
        Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface.copy(alpha = 0.78f))
            Spacer(Modifier.width(4.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
    }
}

@Composable
private fun LockedInfoRow(
    icon: ImageVector,
    title: String,
    value: String
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = cs.primary)
    }
}

@Composable
private fun LanguageDropdownCard(
    icon: ImageVector,
    label: String,
    selectedTag: String,
    onSelect: (String) -> Unit,
    pulseAlphaState: State<Float>? = null,
    testTag: String? = null
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    var expanded by remember { mutableStateOf(false) }
    val selectedLang = remember(selectedTag) {
        SupportedLanguages.firstOrNull { it.tag == selectedTag } ?: SupportedLanguages.first()
    }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) SupportedLanguages
        else SupportedLanguages.filter {
            it.nativeName.contains(query, true) ||
                it.englishName.contains(query, true) ||
                it.tag.contains(query, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = cs.onSurface.copy(alpha = 0.80f),
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
        )

        val langTriggerInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = { expanded = !expanded },
            interactionSource = langTriggerInteraction,
            shape = RoundedCornerShape(10.dp),
            color = cs.surfaceVariant,
            border = BorderStroke(1.2.dp, if (expanded) cs.primary else extra.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .hoverInteractive(langTriggerInteraction, cornerRadius = 10.dp, hoverBorderColor = cs.secondary)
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
                    text = "${selectedLang.flagEmoji} ${selectedLang.nativeName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                Spacer(Modifier.width(8.dp))
                RecommendationPill(
                    text = selectedLang.tag.uppercase(),
                    tone = BadgeTone.BALANCED,
                    pulseAlphaState = pulseAlphaState,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (extra.isDark) cs.surface else Color.White,
                border = BorderStroke(1.2.dp, extra.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.settings_search_lang)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filtered.forEach { lang ->
                            val isSelected = lang.tag == selectedTag
                            val langOptInteraction = remember(lang.tag) { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    onSelect(lang.tag)
                                    query = ""
                                    expanded = false
                                },
                                interactionSource = langOptInteraction,
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) cs.secondaryContainer else cs.surfaceVariant.copy(alpha = if (extra.isDark) 0.45f else 0.35f),
                                border = BorderStroke(
                                    if (isSelected) 1.2.dp else 0.75.dp,
                                    if (isSelected) cs.secondary else extra.borderSubtle.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hoverInteractive(langOptInteraction, cornerRadius = 12.dp, hoverBorderColor = cs.secondary, hoverScale = 1.008f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(lang.flagEmoji, style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lang.nativeName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) cs.onSecondaryContainer else cs.onSurface
                                        )
                                        Text(
                                            text = lang.englishName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) cs.onSecondaryContainer.copy(alpha = 0.85f) else cs.onSurface.copy(alpha = 0.80f)
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = cs.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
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
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val overlayOk = remember(tick, ctx) { Settings.canDrawOverlays(ctx) }
    val micOk = remember(tick, ctx) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(tick, ctx) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(tick, ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val audioRoutingOk = remember(tick, ctx) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.MODIFY_AUDIO_SETTINGS) == PackageManager.PERMISSION_GRANTED
    }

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

@Composable
private fun AboutAppDialog(
    onDismiss: () -> Unit,
    onOpenGitHub: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val repo = BuildConfig.GITHUB_REPO.ifBlank { "aungko00/ClearRec" }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.clearrec_icon_fg_1798633336756),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface.copy(alpha = 0.84f)
                )
                HorizontalDivider(color = extra.borderSubtle.copy(alpha = 0.7f))
                AboutMetaRow(
                    label = stringResource(R.string.about_version_label),
                    value = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                )
                AboutMetaRow(
                    label = stringResource(R.string.about_storage_label),
                    value = stringResource(R.string.about_storage_value)
                )
                AboutMetaRow(
                    label = stringResource(R.string.about_privacy_label),
                    value = stringResource(R.string.about_privacy_value)
                )
                AboutMetaRow(
                    label = stringResource(R.string.about_watermark_label),
                    value = stringResource(R.string.about_watermark_value)
                )
                AboutMetaRow(
                    label = stringResource(R.string.about_source_label),
                    value = "github.com/$repo"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenGitHub) {
                Text(stringResource(R.string.about_open_github), color = cs.primary)
            }
        }
    )
}

@Composable
private fun AboutMetaRow(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurface
        )
    }
}
