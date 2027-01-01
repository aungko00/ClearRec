package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.example.util.safeStartActivity
import java.io.File

@Composable
fun AppUpdateDialog(
    state: UpdateState,
    savedToken: String,
    onCheck: () -> Unit,
    onDownloadInstall: (UpdateInfo) -> Unit,
    onInstallNow: (File) -> Unit,
    onSaveTokenAndCheck: (String) -> Unit,
    onClearToken: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    var showTokenEditor by remember(state) {
        mutableStateOf(state is UpdateState.PrivateRepoNeedsToken)
    }
    var tokenDraft by remember(savedToken) { mutableStateOf(savedToken) }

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
            border = BorderStroke(1.dp, extra.borderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = cs.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.update_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.update_current_version,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = state !is UpdateState.Downloading
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close)
                        )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_check_button")
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    UpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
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
                            color = extra.statusReady.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extra.statusReady.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    is UpdateState.UpdateAvailable -> {
                        val info = state.info
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_available, info.versionName, info.versionCode),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSurface
                                )
                                if (info.sizeBytes > 0L) {
                                    Text(
                                        text = "${info.apkName} · ${FormatUtils.formatBytes(info.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                if (info.releaseNotes.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.update_release_notes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.secondary
                                    )
                                    Text(
                                        text = info.releaseNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurface
                                    )
                                }
                            }
                        }
                        if (!AppUpdateManager.canInstallPackages(ctx)) {
                            Text(
                                text = stringResource(R.string.update_install_perm_needed),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.tertiary
                            )
                        }
                        Text(
                            text = stringResource(R.string.update_install_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Button(
                            onClick = { onDownloadInstall(info) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_install_button")
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.update_download_install))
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
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(state.downloadedBytes)} / ${FormatUtils.formatBytes(state.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extra.statusReady.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extra.statusReady.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.update_install_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Button(
                            onClick = { onInstallNow(state.apkFile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_install_now_button")
                        ) {
                            Text(stringResource(R.string.update_install_now))
                        }
                    }

                    UpdateState.PrivateRepoNeedsToken -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.tertiaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, tint = cs.tertiary, modifier = Modifier.size(20.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.update_private_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.update_private_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.update_retry))
                        }
                    }
                }

                // Collapsible private-repo GitHub token section
                if (state !is UpdateState.Downloading) {
                    TextButton(
                        onClick = { showTokenEditor = !showTokenEditor },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.update_token_toggle), style = MaterialTheme.typography.labelMedium)
                    }

                    AnimatedVisibility(visible = showTokenEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tokenDraft,
                                onValueChange = { tokenDraft = it },
                                label = { Text(stringResource(R.string.update_token_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_token_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (savedToken.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            tokenDraft = ""
                                            onClearToken()
                                        }
                                    ) {
                                        Text(stringResource(R.string.update_token_clear), color = cs.error)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Button(
                                    onClick = { onSaveTokenAndCheck(tokenDraft) },
                                    modifier = Modifier.testTag("update_token_save_button")
                                ) {
                                    Text(stringResource(R.string.update_token_save))
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateManager.RELEASES_PAGE_URL))
                            ctx.safeStartActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_open_releases_button")
                    ) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_open_releases))
                    }
                }
            }
        }
    }
}
