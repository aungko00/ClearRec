package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.hoverInteractive
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.FormatUtils
import com.example.data.QualityPreset
import com.example.data.RecordingConfig
import com.example.data.RecordingSessionState
import com.example.ui.theme.LocalClearRecColors
import com.example.ui.theme.ThemeMode

@Composable
fun RecordScreen(
    config: RecordingConfig,
    sessionState: RecordingSessionState,
    storageFreeBytes: Long,
    onStartClick: () -> Unit,
    onCancelCountdown: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onSnapshot: () -> Unit,
    onToggleBrushLive: () -> Unit,
    onToggleFacecamLive: () -> Unit,
    onPresetSelected: (QualityPreset) -> Unit,
    onCycleAudio: () -> Unit,
    onToggleFloating: () -> Unit,
    onToggleFacecam: () -> Unit,
    onToggleBrush: () -> Unit,
    onCycleCountdown: () -> Unit,
    onToggleWatermark: () -> Unit,
    onToggleThemeQuick: () -> Unit,
    onOpenLibrary: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalClearRecColors.current
    val cs = MaterialTheme.colorScheme
    val isLive = sessionState is RecordingSessionState.Recording
    val isPaused = (sessionState as? RecordingSessionState.Recording)?.isPaused == true
    val isCountdown = sessionState is RecordingSessionState.Countdown

    val pulseTransition = rememberInfiniteTransition(label = "recordPulse")
    val haloScaleState = pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    val haloAlphaState = pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloAlpha"
    )
    val dotScaleState = pulseTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotScale"
    )
    val dotAlphaState = pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // Minimal Studio Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isLive && !isPaused) extra.statusLive else cs.primary.copy(alpha = 0.85f))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onBackground
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = cs.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extra.borderSubtle)
                    ) {
                        Text(
                            text = FormatUtils.formatBytes(storageFreeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    val themeToggleInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = onToggleThemeQuick,
                        interactionSource = themeToggleInteraction,
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, extra.borderSubtle),
                        modifier = Modifier
                            .size(48.dp)
                            .hoverInteractive(themeToggleInteraction, cornerRadius = 10.dp, hoverBorderColor = cs.primary)
                            .testTag("quick_theme_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (extra.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = stringResource(R.string.settings_theme),
                                tint = cs.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Completion / Error Banner
            AnimatedVisibility(
                visible = sessionState is RecordingSessionState.Completed || sessionState is RecordingSessionState.Error,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val isError = sessionState is RecordingSessionState.Error
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = if (isError) cs.errorContainer else cs.secondaryContainer,
                    border = BorderStroke(1.dp, if (isError) cs.error.copy(alpha = 0.4f) else cs.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isError) Icons.Rounded.Close else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isError) cs.error else cs.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = when (sessionState) {
                                is RecordingSessionState.Completed -> stringResource(R.string.studio_saved_banner)
                                is RecordingSessionState.Error -> sessionState.message
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) cs.onErrorContainer else cs.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isError) {
                            TextButton(
                                onClick = {
                                    onDismissBanner()
                                    onOpenLibrary()
                                }
                            ) {
                                Text(stringResource(R.string.studio_open_player))
                            }
                        }
                        IconButton(onClick = onDismissBanner) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Hero Studio Card (fits cleanly in upper area with zero scroll)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = cs.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isLive && !isPaused) cs.primary else extra.borderSubtle
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    if (isLive && !isPaused) cs.primary.copy(alpha = 0.16f)
                                    else cs.secondary.copy(alpha = if (extra.isDark) 0.10f else 0.06f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Status Badge
                        val statusText = when {
                            isLive && isPaused -> stringResource(R.string.studio_paused)
                            isLive -> stringResource(R.string.studio_recording)
                            sessionState is RecordingSessionState.Saving -> stringResource(R.string.studio_saving)
                            isCountdown -> stringResource(R.string.studio_countdown_label)
                            else -> stringResource(R.string.studio_ready)
                        }
                        val statusTint = when {
                            isLive && isPaused -> extra.statusWarning
                            isLive -> extra.statusLive
                            isCountdown -> cs.secondary
                            else -> extra.statusReady
                        }
                        Surface(
                            color = statusTint.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusTint)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusTint
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Live Timer / Countdown Readout (JetBrains Mono tabular)
                        val primaryNumber = when (sessionState) {
                            is RecordingSessionState.Recording -> FormatUtils.formatDuration(sessionState.elapsedMs)
                            is RecordingSessionState.Countdown -> "${sessionState.remainingSec}"
                            else -> "00:00"
                        }
                        Text(
                            text = primaryNumber,
                            style = MaterialTheme.typography.displayLarge,
                            color = cs.onSurface
                        )

                        Spacer(Modifier.height(4.dp))

                        // Clean spec line
                        val specText = if (sessionState is RecordingSessionState.Recording) {
                            "≈ ${FormatUtils.formatBytes(sessionState.estimatedBytes)} · ${config.resolution.label} · ${config.fps} FPS"
                        } else {
                            val codec = if (config.useHevc) "HEVC" else "H.264"
                            "${config.resolution.label} · ${config.fps} FPS · ${config.bitrateMbps} Mbps · $codec"
                        }
                        Text(
                            text = specText,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(Modifier.height(14.dp))

                        // Central Tactile Record Button
                        if (isCountdown) {
                            Button(
                                onClick = onCancelCountdown,
                                colors = ButtonDefaults.buttonColors(containerColor = cs.surfaceVariant),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("cancel_countdown_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_cancel),
                                    color = cs.onSurface
                                )
                            }
                        } else if (isLive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                LiveCircleAction(
                                    icon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = stringResource(if (isPaused) R.string.studio_resume else R.string.studio_pause),
                                    tint = if (isPaused) extra.statusReady else extra.statusWarning,
                                    onClick = onPauseResume,
                                    testTag = "pause_resume_button"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .testTag("stop_record_button")
                                        .clip(CircleShape)
                                        .background(cs.primary)
                                        .clickable(onClick = onStop)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = stringResource(R.string.studio_stop),
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                LiveCircleAction(
                                    icon = Icons.Rounded.CameraAlt,
                                    label = stringResource(R.string.studio_snapshot),
                                    tint = cs.secondary,
                                    onClick = onSnapshot,
                                    testTag = "snapshot_live_button"
                                )
                            }
                            if (config.brushEnabled || config.facecamEnabled) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val rec = sessionState as RecordingSessionState.Recording
                                    if (config.brushEnabled) {
                                        SmallPillToggle(
                                            icon = Icons.Rounded.Brush,
                                            label = stringResource(R.string.studio_brush),
                                            active = rec.isBrushOpen,
                                            onClick = onToggleBrushLive
                                        )
                                    }
                                    if (config.facecamEnabled) {
                                        SmallPillToggle(
                                            icon = Icons.Rounded.Videocam,
                                            label = stringResource(R.string.studio_facecam),
                                            active = rec.isFacecamOpen,
                                            onClick = onToggleFacecamLive
                                        )
                                    }
                                }
                            }
                        } else {
                            val startInteraction = remember { MutableInteractionSource() }
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(98.dp)
                                        .graphicsLayer {
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            alpha = haloAlphaState.value * 0.65f
                                        }
                                        .clip(CircleShape)
                                        .background(cs.primary)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(86.dp)
                                        .graphicsLayer {
                                            val s = haloScaleState.value * 0.96f
                                            scaleX = s
                                            scaleY = s
                                            alpha = haloAlphaState.value * 0.42f
                                        }
                                        .clip(CircleShape)
                                        .background(cs.primary)
                                )
                                Surface(
                                    onClick = onStartClick,
                                    interactionSource = startInteraction,
                                    shape = CircleShape,
                                    color = cs.primary,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .hoverInteractive(
                                            interactionSource = startInteraction,
                                            cornerRadius = 38.dp,
                                            hoverBorderColor = Color.White,
                                            hoverScale = 1.04f,
                                            pressScale = 0.94f
                                        )
                                        .testTag("start_record_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.FiberManualRecord,
                                            contentDescription = stringResource(R.string.studio_tap_to_record),
                                            tint = Color.White,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.studio_tap_to_record),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            }

            Spacer(Modifier.height(12.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
            // Quality Presets Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip(
                    label = stringResource(R.string.studio_preset_standard),
                    selected = config.activePresetName == QualityPreset.STANDARD.name,
                    onClick = { onPresetSelected(QualityPreset.STANDARD) }
                )
                PresetChip(
                    label = stringResource(R.string.studio_preset_game),
                    selected = config.activePresetName == QualityPreset.GAME_60.name,
                    onClick = { onPresetSelected(QualityPreset.GAME_60) }
                )
                PresetChip(
                    label = stringResource(R.string.studio_preset_ultra),
                    selected = config.activePresetName == QualityPreset.ULTRA.name,
                    onClick = { onPresetSelected(QualityPreset.ULTRA) }
                )
                PresetChip(
                    label = stringResource(R.string.studio_preset_eco),
                    selected = config.activePresetName == QualityPreset.ECO_480.name,
                    onClick = { onPresetSelected(QualityPreset.ECO_480) }
                )
                PresetChip(
                    label = stringResource(R.string.studio_preset_compact),
                    selected = config.activePresetName == QualityPreset.COMPACT.name,
                    onClick = { onPresetSelected(QualityPreset.COMPACT) }
                )
            }

            Spacer(Modifier.height(12.dp))

            // Quick Controls Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.studio_quick_controls),
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onBackground
                )
            }

            Spacer(Modifier.height(8.dp))

            val stateOn = stringResource(R.string.state_on)
            val stateOff = stringResource(R.string.state_off)
            val audioLabel = when (config.audioSource) {
                AudioSourceMode.INTERNAL_AND_MIC -> stringResource(R.string.audio_internal_mic)
                AudioSourceMode.INTERNAL -> stringResource(R.string.audio_internal)
                AudioSourceMode.MIC -> stringResource(R.string.audio_mic)
                AudioSourceMode.MUTE -> stringResource(R.string.audio_mute)
            }
            val audioIcon = when (config.audioSource) {
                AudioSourceMode.MUTE -> Icons.Outlined.MicOff
                AudioSourceMode.INTERNAL -> Icons.Outlined.VolumeUp
                else -> Icons.Outlined.Mic
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickControlTile(
                        icon = audioIcon,
                        title = stringResource(R.string.studio_audio),
                        subtitle = audioLabel,
                        active = config.audioSource != AudioSourceMode.MUTE,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onCycleAudio,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_audio")
                    )
                    QuickControlTile(
                        icon = Icons.Outlined.Layers,
                        title = stringResource(R.string.studio_floating),
                        subtitle = if (config.floatingEnabled) stateOn else stateOff,
                        active = config.floatingEnabled,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onToggleFloating,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_floating")
                    )
                    QuickControlTile(
                        icon = Icons.Outlined.Videocam,
                        title = stringResource(R.string.studio_facecam),
                        subtitle = if (config.facecamEnabled) stateOn else stateOff,
                        active = config.facecamEnabled,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onToggleFacecam,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_facecam")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickControlTile(
                        icon = Icons.Outlined.Brush,
                        title = stringResource(R.string.studio_brush),
                        subtitle = if (config.brushEnabled) stateOn else stateOff,
                        active = config.brushEnabled,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onToggleBrush,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_brush")
                    )
                    QuickControlTile(
                        icon = Icons.Outlined.Timer,
                        title = stringResource(R.string.studio_countdown),
                        subtitle = if (config.countdownSec == 0) stateOff else "${config.countdownSec}s",
                        active = config.countdownSec > 0,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onCycleCountdown,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_countdown")
                    )
                    QuickControlTile(
                        icon = Icons.Outlined.AutoAwesome,
                        title = stringResource(R.string.studio_watermark),
                        subtitle = stringResource(R.string.state_on_locked),
                        active = true,
                        locked = true,
                        dotScaleState = dotScaleState,
                        dotAlphaState = dotAlphaState,
                        onClick = onToggleWatermark,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_watermark")
                    )
                }
            }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) cs.primary else cs.surface,
        border = BorderStroke(1.dp, if (selected) cs.primary else extra.borderSubtle),
        modifier = Modifier
            .height(48.dp)
            .hoverInteractive(interaction, cornerRadius = 10.dp, hoverBorderColor = cs.primary)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) cs.onPrimary else cs.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickControlTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    locked: Boolean = false,
    dotScaleState: State<Float>? = null,
    dotAlphaState: State<Float>? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(12.dp),
        color = if (active) cs.surfaceVariant.copy(alpha = 0.65f) else cs.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) cs.primary.copy(alpha = 0.7f) else extra.borderSubtle
        ),
        modifier = modifier
            .height(70.dp)
            .hoverInteractive(interaction, cornerRadius = 12.dp, hoverBorderColor = cs.primary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (active) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
                if (locked) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.state_on_locked),
                        tint = cs.primary,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                if (active && dotScaleState != null && dotAlphaState != null) {
                                    val s = dotScaleState.value
                                    scaleX = s
                                    scaleY = s
                                    alpha = dotAlphaState.value
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                }
                            }
                            .clip(CircleShape)
                            .background(if (active) cs.primary else cs.outline)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) cs.primary else cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveCircleAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            shape = CircleShape,
            color = cs.surfaceVariant,
            border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
            modifier = Modifier
                .size(54.dp)
                .hoverInteractive(interaction, cornerRadius = 27.dp, hoverBorderColor = tint, hoverScale = 1.05f)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun SmallPillToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        color = if (active) cs.secondaryContainer else cs.surfaceVariant,
        modifier = Modifier
            .height(48.dp)
            .hoverInteractive(interaction, cornerRadius = 24.dp, hoverBorderColor = cs.secondary)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) cs.secondary else cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant
            )
        }
    }
}
