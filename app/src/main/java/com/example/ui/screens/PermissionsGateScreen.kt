package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.LocalClearRecColors
import com.example.util.safeStartActivity

data class PermissionSnapshot(
    val notifGranted: Boolean,
    val micGranted: Boolean,
    val camGranted: Boolean,
    val overlayGranted: Boolean
) {
    val grantedCount: Int
        get() = listOf(notifGranted, micGranted, camGranted, overlayGranted).count { it }
    val totalCount: Int = 4
    val allGranted: Boolean get() = grantedCount == totalCount
    val allRuntimeGranted: Boolean get() = notifGranted && micGranted && camGranted
}

fun readPermissionSnapshot(ctx: Context): PermissionSnapshot {
    val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val micOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val camOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val overlayOk = Settings.canDrawOverlays(ctx)
    return PermissionSnapshot(notifOk, micOk, camOk, overlayOk)
}

@Composable
fun PermissionsGateScreen(
    onAllGranted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshTick by remember { mutableIntStateOf(0) }
    val snapshot = remember(refreshTick, ctx) { readPermissionSnapshot(ctx) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val batchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val singleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val requestMissingRuntime: () -> Unit = {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !snapshot.notifGranted) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (!snapshot.micGranted) needed += Manifest.permission.RECORD_AUDIO
        if (!snapshot.camGranted) needed += Manifest.permission.CAMERA
        if (needed.isNotEmpty()) {
            batchLauncher.launch(needed.toTypedArray())
        }
    }

    val openOverlaySettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${ctx.packageName}")
        )
        ctx.safeStartActivity(intent)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(10.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(cs.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = stringResource(R.string.gate_title),
                    tint = cs.primary,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.gate_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = cs.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.gate_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = if (snapshot.allGranted) extra.statusReady.copy(alpha = 0.16f) else cs.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (snapshot.allGranted) extra.statusReady.copy(alpha = 0.6f) else extra.borderSubtle
                )
            ) {
                Text(
                    text = stringResource(R.string.gate_progress, snapshot.grantedCount, snapshot.totalCount),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (snapshot.allGranted) extra.statusReady else cs.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PermissionGateCard(
                    icon = Icons.Outlined.Layers,
                    title = stringResource(R.string.perm_overlay),
                    description = stringResource(R.string.gate_overlay_desc),
                    granted = snapshot.overlayGranted,
                    onEnable = openOverlaySettings,
                    testTag = "gate_overlay_button"
                )
                PermissionGateCard(
                    icon = Icons.Outlined.Notifications,
                    title = stringResource(R.string.perm_notifications),
                    description = stringResource(R.string.gate_notif_desc),
                    granted = snapshot.notifGranted,
                    onEnable = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            singleLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    testTag = "gate_notif_button"
                )
                PermissionGateCard(
                    icon = Icons.Outlined.Mic,
                    title = stringResource(R.string.perm_microphone),
                    description = stringResource(R.string.gate_mic_desc),
                    granted = snapshot.micGranted,
                    onEnable = { singleLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    testTag = "gate_mic_button"
                )
                PermissionGateCard(
                    icon = Icons.Outlined.Videocam,
                    title = stringResource(R.string.perm_camera),
                    description = stringResource(R.string.gate_cam_desc),
                    granted = snapshot.camGranted,
                    onEnable = { singleLauncher.launch(Manifest.permission.CAMERA) },
                    testTag = "gate_cam_button"
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!snapshot.allRuntimeGranted) {
                Button(
                    onClick = requestMissingRuntime,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("gate_allow_runtime_button")
                ) {
                    Text(
                        text = stringResource(R.string.gate_grant_runtime),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (extra.isDark) Color(0xFF06131D) else Color.White
                    )
                }
            }

            Button(
                onClick = onAllGranted,
                enabled = snapshot.allGranted,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    disabledContainerColor = cs.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("gate_continue_button")
            ) {
                Text(
                    text = stringResource(R.string.gate_continue),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (snapshot.allGranted) Color.White else cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionGateCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onEnable: () -> Unit,
    testTag: String
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(
            1.dp,
            if (granted) extra.statusReady.copy(alpha = 0.55f) else extra.borderSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (granted) extra.statusReady.copy(alpha = 0.16f) else cs.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (granted) extra.statusReady else cs.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(8.dp))

            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.perm_granted),
                    tint = extra.statusReady,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                TextButton(
                    onClick = onEnable,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(
                        text = stringResource(R.string.perm_enable),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.primary
                    )
                }
            }
        }
    }
}
