package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
    val extra = LocalClearRecColors.current

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showPrefixDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }

    val currentLang = remember(config.languageTag) {
        SupportedLanguages.firstOrNull { it.tag == config.languageTag } ?: SupportedLanguages.first()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onBackground
            )

            Spacer(Modifier.height(18.dp))

            // 1. Appearance & Language (High priority, easy to reach!)
            SectionLabel(stringResource(R.string.settings_section_appearance))
            SettingsCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = cs.secondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ChoicePill(stringResource(R.string.settings_theme_system), config.themeMode == ThemeMode.SYSTEM, Modifier.weight(1f)) {
                            onSetThemeMode(ThemeMode.SYSTEM)
                        }
                        ChoicePill(stringResource(R.string.settings_theme_dark), config.themeMode == ThemeMode.DARK, Modifier.weight(1f)) {
                            onSetThemeMode(ThemeMode.DARK)
                        }
                        ChoicePill(stringResource(R.string.settings_theme_light), config.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) {
                            onSetThemeMode(ThemeMode.LIGHT)
                        }
                    }
                }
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

            // 2. Video Engine
            SectionLabel(stringResource(R.string.settings_section_video))
            SettingsCard {
                PillRow(
                    label = stringResource(R.string.settings_resolution),
                    options = ResolutionOption.entries.map { it.label },
                    selectedIndex = ResolutionOption.entries.indexOf(config.resolution),
                    onSelect = { onSetResolution(ResolutionOption.entries[it]) }
                )
                SettingsDivider()
                val fpsOpts = listOf(24, 30, 60, 90, 120)
                PillRow(
                    label = stringResource(R.string.settings_fps),
                    options = fpsOpts.map { "$it" },
                    selectedIndex = fpsOpts.indexOf(config.fps).coerceAtLeast(0),
                    onSelect = { onSetFps(fpsOpts[it]) }
                )
                SettingsDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.settings_bitrate), style = MaterialTheme.typography.titleMedium)
                        Text("${config.bitrateMbps} Mbps", style = MaterialTheme.typography.labelMedium, color = cs.secondary)
                    }
                    Slider(
                        value = config.bitrateMbps.toFloat(),
                        onValueChange = { onSetBitrate(it.toInt()) },
                        valueRange = 2f..32f
                    )
                }
                SettingsDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_codec),
                    checked = config.useHevc,
                    onCheckedChange = onSetUseHevc
                )
                SettingsDivider()
                val orientLabels = listOf(
                    stringResource(R.string.settings_orientation_auto),
                    stringResource(R.string.settings_orientation_portrait),
                    stringResource(R.string.settings_orientation_landscape)
                )
                PillRow(
                    label = stringResource(R.string.settings_orientation),
                    options = orientLabels,
                    selectedIndex = OrientationMode.entries.indexOf(config.orientation),
                    onSelect = { onSetOrientation(OrientationMode.entries[it]) }
                )
            }

            Spacer(Modifier.height(18.dp))

            // 3. Audio
            SectionLabel(stringResource(R.string.settings_section_audio))
            SettingsCard {
                val audioLabels = listOf(
                    stringResource(R.string.audio_internal_mic),
                    stringResource(R.string.audio_internal),
                    stringResource(R.string.audio_mic),
                    stringResource(R.string.audio_mute)
                )
                PillRow(
                    label = stringResource(R.string.settings_audio_source),
                    options = audioLabels,
                    selectedIndex = AudioSourceMode.entries.indexOf(config.audioSource),
                    onSelect = { onSetAudioSource(AudioSourceMode.entries[it]) }
                )
                SettingsDivider()
                val aBitrates = listOf(64, 128, 192, 256)
                PillRow(
                    label = stringResource(R.string.settings_audio_bitrate),
                    options = aBitrates.map { "${it}k" },
                    selectedIndex = aBitrates.indexOf(config.audioBitrateKbps).coerceAtLeast(1),
                    onSelect = { onSetAudioBitrate(aBitrates[it]) }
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
                val cdOpts = listOf(0, 3, 5, 10)
                PillRow(
                    label = stringResource(R.string.settings_countdown),
                    options = cdOpts.map { if (it == 0) "OFF" else "${it}s" },
                    selectedIndex = cdOpts.indexOf(config.countdownSec).coerceAtLeast(1),
                    onSelect = { onSetCountdown(cdOpts[it]) }
                )
                SettingsDivider()
                PillRow(
                    label = stringResource(R.string.settings_facecam_shape),
                    options = listOf(
                        stringResource(R.string.settings_facecam_circle),
                        stringResource(R.string.settings_facecam_square)
                    ),
                    selectedIndex = FacecamShape.entries.indexOf(config.facecamShape),
                    onSelect = { onSetFacecamShape(FacecamShape.entries[it]) }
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
            onRequestNotif = onRequestNotifPermission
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
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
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
private fun PillRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, opt ->
                ChoicePill(opt, idx == selectedIndex, Modifier.weight(1f)) { onSelect(idx) }
            }
        }
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.secondaryContainer else cs.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) cs.secondary.copy(alpha = 0.6f) else extra.borderSubtle),
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                maxLines = 1
            )
        }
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
    onRequestNotif: () -> Unit
) {
    val ctx = LocalContext.current
    val overlayOk = Settings.canDrawOverlays(ctx)
    val micOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val camOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_permissions)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PermStatusRow(stringResource(R.string.perm_overlay), overlayOk, onRequestOverlay)
                PermStatusRow(stringResource(R.string.perm_microphone), micOk, onRequestMic)
                PermStatusRow(stringResource(R.string.perm_camera), camOk, onRequestCam)
                PermStatusRow(stringResource(R.string.perm_notifications), notifOk, onRequestNotif)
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
