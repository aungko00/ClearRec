package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.data.FormatUtils
import com.example.ui.theme.LocalClearRecColors
import com.example.util.AppUpdateManager
import com.example.util.UpdateInfo
import com.example.util.UpdateState
import java.io.File

/**
 * Clean in-app update dialog modeled after the user's Screenshot 3 (ART Care):
 * - Rounded app icon + title/subtitle + circular close button
 * - Current version -> New version comparison card
 * - What's New bordered notes box
 * - Android APK filename + size row
 * - Full-width Download & Install Update pill button
 * - Skip this version + Later action row (NO Open GitHub Releases button)
 */
@Composable
fun AppUpdateDialog(
    state: UpdateState,
    onCheck: () -> Unit,
    onDownloadInstall: (UpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onSkipVersion: (Int) -> Unit,
    onInstallNow: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current

    Dialog(
        onDismissRequest = {
            if (state !is UpdateState.Downloading) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extra.borderSubtle),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: App Icon + Title/Subtitle + Circular X Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, extra.borderSubtle),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.clearrec_icon_fg_1798633336756),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state is UpdateState.UpdateAvailable) {
                                stringResource(R.string.update_available_title)
                            } else {
                                stringResource(R.string.update_title)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface
                        )
                        Text(
                            text = if (state is UpdateState.UpdateAvailable) {
                                stringResource(R.string.update_ready_subtitle)
                            } else {
                                stringResource(
                                    R.string.update_current_version,
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, extra.borderSubtle)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            enabled = state !is UpdateState.Downloading
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close),
                                tint = cs.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                when (state) {
                    UpdateState.Idle -> {
                        Text(
                            text = stringResource(R.string.update_install_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                        Button(
                            onClick = onCheck,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("update_check_button")
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    UpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text(
                                text = stringResource(R.string.update_checking),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface
                            )
                        }
                    }

                    is UpdateState.UpToDate -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extra.statusReady.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, extra.statusReady.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = extra.statusReady)
                                Text(
                                    text = stringResource(R.string.update_up_to_date, state.currentVersionName),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCheck,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    is UpdateState.UpdateAvailable -> {
                        val info = state.info
                        // Current version -> New version card (exact Screenshot 3 style)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.update_label_current),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurface
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.update_label_new),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "v${info.versionName}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = cs.primary
                                    )
                                }
                            }
                        }

                        // What's New box
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.update_whats_new),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.surface,
                                border = BorderStroke(1.dp, extra.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val notes = info.releaseNotes.trim().ifBlank {
                                    stringResource(R.string.update_default_notes)
                                }
                                Text(
                                    text = if (notes.startsWith("•") || notes.startsWith("-")) notes else "• $notes",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }

                        // APK filename + size row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Android APK: ${info.apkName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (info.sizeBytes > 0L) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = FormatUtils.formatBytes(info.sizeBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurface
                                )
                            }
                        }

                        if (!AppUpdateManager.canInstallPackages(ctx)) {
                            Text(
                                text = stringResource(R.string.update_install_perm_needed),
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.statusWarning
                            )
                        }

                        // Primary full-width pill button
                        val dlInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onDownloadInstall(info) },
                            interactionSource = dlInteraction,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primaryContainer,
                                contentColor = cs.onPrimaryContainer
                            ),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .hoverInteractive(dlInteraction, cornerRadius = 25.dp, hoverBorderColor = cs.primary)
                                .testTag("update_download_install_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.update_download_install),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        // Bottom action row: Skip this version | Later
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val skipInteraction = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = { onSkipVersion(info.versionCode) },
                                interactionSource = skipInteraction,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, extra.borderSubtle),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(48.dp)
                                    .hoverInteractive(skipInteraction, cornerRadius = 24.dp, hoverBorderColor = cs.secondary)
                                    .testTag("update_skip_version_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.update_skip_version),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val laterInteraction = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = onDismiss,
                                interactionSource = laterInteraction,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, extra.borderSubtle),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .hoverInteractive(laterInteraction, cornerRadius = 24.dp, hoverBorderColor = cs.secondary)
                                    .testTag("update_later_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.update_later),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    is UpdateState.Downloading -> {
                        val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                        Text(
                            text = stringResource(R.string.update_downloading, pct),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(state.downloadedBytes)} / ${FormatUtils.formatBytes(state.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        OutlinedButton(
                            onClick = onCancelDownload,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_cancel_download_button")
                        ) {
                            Text(stringResource(R.string.update_cancel))
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        if (state.signatureMismatch) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.errorContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, cs.error.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = cs.error)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = stringResource(R.string.update_sig_mismatch_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = cs.error
                                        )
                                        Text(
                                            text = stringResource(R.string.update_sig_mismatch_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurface
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { AppUpdateManager.openAppInfoForUninstall(ctx) },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, cs.error.copy(alpha = 0.6f)),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(stringResource(R.string.update_open_app_info), color = cs.error, maxLines = 1)
                                }
                                Button(
                                    onClick = { onInstallNow(state.apkFile) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(stringResource(R.string.update_install_now), maxLines = 1)
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.statusReady.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, extra.statusReady.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = extra.statusReady)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (state.info.sha256.isNotEmpty()) {
                                            Text(
                                                text = stringResource(R.string.update_verified),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extra.statusReady
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.update_install_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurface
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = { onInstallNow(state.apkFile) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("update_install_now_button")
                            ) {
                                Text(stringResource(R.string.update_install_now))
                            }
                        }
                    }

                    UpdateState.NoReleaseYet -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Info, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                Text(
                                    text = stringResource(R.string.update_no_release),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCheck,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    is UpdateState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.errorContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, cs.error.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = cs.error)
                                Text(
                                    text = stringResource(R.string.update_error_prefix, state.message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCheck,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, extra.borderSubtle),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(stringResource(R.string.update_retry))
                        }
                    }
                }
            }
        }
    }
}
