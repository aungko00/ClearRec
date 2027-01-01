package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.FormatUtils
import com.example.data.ToolJobState
import com.example.data.ToolType
import com.example.media.NativeMediaProcessor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalClearRecColors

/**
 * Crisp Outlined Editorial Tools Studio — hairline borders, numbered index tags (01–06),
 * restrained monochrome line iconography, and disciplined typographic hierarchy.
 */
@Composable
fun ToolsScreen(
    mediaProcessor: NativeMediaProcessor,
    toolJob: ToolJobState,
    preselectedUri: Uri?,
    preselectedTool: ToolType?,
    onConsumePreselection: () -> Unit,
    onRunTrim: (Uri, Long, Long) -> Unit,
    onRunGif: (Uri, Long, Long, Int, Int) -> Unit,
    onRunCompress: (Uri, Int) -> Unit,
    onRunExtractAudio: (Uri) -> Unit,
    onRunExtractFrame: (Uri, Long) -> Unit,
    onCancelJob: () -> Unit,
    onClearJob: () -> Unit,
    onShareUri: (Uri, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current

    var pendingTool by remember { mutableStateOf<ToolType?>(null) }
    var activeTool by remember { mutableStateOf<ToolType?>(null) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(preselectedUri, preselectedTool) {
        if (preselectedUri != null && preselectedTool != null) {
            selectedUri = preselectedUri
            activeTool = preselectedTool
            onConsumePreselection()
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            activeTool = pendingTool ?: ToolType.TRIM
            pendingTool = null
        }
    }

    fun openTool(tool: ToolType) {
        pendingTool = tool
        onClearJob()
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.nav_tools),
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onBackground
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.tools_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                Text(
                    text = "06",
                    fontFamily = JetBrainsMono,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = extra.borderSubtle, thickness = 1.dp)
            Spacer(Modifier.height(14.dp))

            // Primary Editorial Featured Row (Trim & Compress)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialToolRow(
                    index = "01",
                    icon = Icons.Outlined.ContentCut,
                    title = stringResource(R.string.tool_trim_title),
                    desc = stringResource(R.string.tool_trim_desc),
                    onClick = { openTool(ToolType.TRIM) },
                    modifier = Modifier.testTag("tool_trim_card")
                )
                EditorialToolRow(
                    index = "02",
                    icon = Icons.Outlined.BurstMode,
                    title = stringResource(R.string.tool_gif_title),
                    desc = stringResource(R.string.tool_gif_desc),
                    onClick = { openTool(ToolType.GIF) },
                    modifier = Modifier.testTag("tool_gif_card")
                )
                EditorialToolRow(
                    index = "03",
                    icon = Icons.Outlined.Compress,
                    title = stringResource(R.string.tool_compress_title),
                    desc = stringResource(R.string.tool_compress_desc),
                    onClick = { openTool(ToolType.COMPRESS) },
                    modifier = Modifier.testTag("tool_compress_card")
                )
                EditorialToolRow(
                    index = "04",
                    icon = Icons.Outlined.GraphicEq,
                    title = stringResource(R.string.tool_audio_title),
                    desc = stringResource(R.string.tool_audio_desc),
                    onClick = { openTool(ToolType.EXTRACT_AUDIO) },
                    modifier = Modifier.testTag("tool_audio_card")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    EditorialToolCompact(
                        index = "05",
                        icon = Icons.Outlined.PhotoFilter,
                        title = stringResource(R.string.tool_frame_title),
                        desc = stringResource(R.string.tool_frame_desc),
                        onClick = { openTool(ToolType.EXTRACT_FRAME) },
                        modifier = Modifier.weight(1f).testTag("tool_frame_card")
                    )
                    EditorialToolCompact(
                        index = "06",
                        icon = Icons.Outlined.MovieCreation,
                        title = stringResource(R.string.tool_import_title),
                        desc = stringResource(R.string.tool_import_desc),
                        onClick = { openTool(ToolType.TRIM) },
                        modifier = Modifier.weight(1f).testTag("tool_import_card")
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Outlined Quick Settings Tile Note
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extra.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tool_qs_tile_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.tool_qs_tile_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (activeTool != null && selectedUri != null) {
        ToolWorkspaceDialog(
            tool = activeTool!!,
            uri = selectedUri!!,
            mediaProcessor = mediaProcessor,
            toolJob = toolJob,
            onDismiss = {
                if (toolJob.isRunning) onCancelJob()
                activeTool = null
                selectedUri = null
                onClearJob()
            },
            onRunTrim = onRunTrim,
            onRunGif = onRunGif,
            onRunCompress = onRunCompress,
            onRunExtractAudio = onRunExtractAudio,
            onRunExtractFrame = onRunExtractFrame,
            onCancelJob = onCancelJob,
            onShareUri = onShareUri
        )
    }
}

@Composable
private fun EditorialToolRow(
    index: String,
    icon: ImageVector,
    title: String,
    desc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extra.borderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = index,
                fontFamily = JetBrainsMono,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = cs.primary,
                modifier = Modifier.width(26.dp)
            )
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = cs.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 21.sp
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 16.sp
                    ),
                    color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EditorialToolCompact(
    index: String,
    icon: ImageVector,
    title: String,
    desc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extra.borderSubtle),
        modifier = modifier.height(116.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = index,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = cs.onSurface,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 20.sp
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 16.sp
                    ),
                    color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToolWorkspaceDialog(
    tool: ToolType,
    uri: Uri,
    mediaProcessor: NativeMediaProcessor,
    toolJob: ToolJobState,
    onDismiss: () -> Unit,
    onRunTrim: (Uri, Long, Long) -> Unit,
    onRunGif: (Uri, Long, Long, Int, Int) -> Unit,
    onRunCompress: (Uri, Int) -> Unit,
    onRunExtractAudio: (Uri) -> Unit,
    onRunExtractFrame: (Uri, Long) -> Unit,
    onCancelJob: () -> Unit,
    onShareUri: (Uri, String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current

    var durationMs by remember(uri) { mutableLongStateOf(5000L) }
    var thumb by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var startFrac by remember(uri) { mutableFloatStateOf(0f) }
    var endFrac by remember(uri) { mutableFloatStateOf(1f) }
    var frameFrac by remember(uri) { mutableFloatStateOf(0.5f) }
    var gifFps by remember { mutableIntStateOf(8) }
    var gifWidth by remember { mutableIntStateOf(320) }
    var compressQuality by remember { mutableIntStateOf(65) }

    LaunchedEffect(uri) {
        val dur = mediaProcessor.getVideoDurationMs(uri).coerceAtLeast(1000L)
        durationMs = dur
        thumb = mediaProcessor.loadFrameThumbnail(uri, (dur * 0.2f).toLong(), 420)
    }

    LaunchedEffect(frameFrac, tool) {
        if (tool == ToolType.EXTRACT_FRAME) {
            thumb = mediaProcessor.loadFrameThumbnail(uri, (durationMs * frameFrac).toLong(), 420)
        }
    }

    val titleRes = when (tool) {
        ToolType.TRIM -> R.string.tool_trim_title
        ToolType.GIF -> R.string.tool_gif_title
        ToolType.COMPRESS -> R.string.tool_compress_title
        ToolType.EXTRACT_AUDIO -> R.string.tool_audio_title
        ToolType.EXTRACT_FRAME -> R.string.tool_frame_title
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, extra.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                    }
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    thumb?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } ?: Text(
                        FormatUtils.formatDuration(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(14.dp))

                when (tool) {
                    ToolType.TRIM, ToolType.GIF -> {
                        val startMs = (durationMs * startFrac).toLong()
                        val endMs = (durationMs * endFrac).toLong().coerceAtLeast(startMs + 500L)
                        Text("${stringResource(R.string.tool_start_sec)}: ${FormatUtils.formatDuration(startMs)}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = startFrac, onValueChange = { startFrac = it.coerceAtMost((endFrac - 0.05f).coerceAtLeast(0f)) })
                        Text("${stringResource(R.string.tool_end_sec)}: ${FormatUtils.formatDuration(endMs)}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = endFrac, onValueChange = { endFrac = it.coerceAtLeast((startFrac + 0.05f).coerceAtMost(1f)) })
                        if (tool == ToolType.GIF) {
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(6, 8, 12).forEach { f ->
                                        EditorialSelectPill("$f FPS", gifFps == f) { gifFps = f }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(240, 320, 420).forEach { w ->
                                        EditorialSelectPill("${w}px", gifWidth == w) { gifWidth = w }
                                    }
                                }
                            }
                        }
                    }
                    ToolType.COMPRESS -> {
                        Text("${stringResource(R.string.tool_quality)}: ${compressQuality}%", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditorialSelectPill("Low 40%", compressQuality == 40) { compressQuality = 40 }
                            EditorialSelectPill("Med 65%", compressQuality == 65) { compressQuality = 65 }
                            EditorialSelectPill("High 80%", compressQuality == 80) { compressQuality = 80 }
                        }
                    }
                    ToolType.EXTRACT_FRAME -> {
                        val frameMs = (durationMs * frameFrac).toLong()
                        Text("${stringResource(R.string.tool_frame_time)}: ${FormatUtils.formatDuration(frameMs)}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = frameFrac, onValueChange = { frameFrac = it })
                    }
                    ToolType.EXTRACT_AUDIO -> {
                        Text(FormatUtils.formatDuration(durationMs), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (toolJob.isRunning) {
                    Text(
                        "${stringResource(R.string.tool_processing)} ${(toolJob.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { toolJob.progress },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onCancelJob,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extra.borderSubtle),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(stringResource(R.string.studio_cancel))
                    }
                } else if (toolJob.outputUri != null) {
                    Surface(
                        color = cs.secondaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = cs.secondary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.tool_done), style = MaterialTheme.typography.labelLarge)
                                Text(toolJob.outputName.orEmpty(), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                val mime = when (tool) {
                                    ToolType.GIF -> "image/gif"
                                    ToolType.EXTRACT_FRAME -> "image/png"
                                    ToolType.EXTRACT_AUDIO -> "audio/mp4"
                                    else -> "video/mp4"
                                }
                                onShareUri(toolJob.outputUri, mime)
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.library_share))
                            }
                        }
                    }
                } else {
                    if (toolJob.errorMessage != null) {
                        Text(
                            toolJob.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = {
                            val startMs = (durationMs * startFrac).toLong()
                            val endMs = (durationMs * endFrac).toLong().coerceAtLeast(startMs + 500L)
                            when (tool) {
                                ToolType.TRIM -> onRunTrim(uri, startMs, endMs)
                                ToolType.GIF -> onRunGif(uri, startMs, endMs, gifFps, gifWidth)
                                ToolType.COMPRESS -> onRunCompress(uri, compressQuality)
                                ToolType.EXTRACT_AUDIO -> onRunExtractAudio(uri)
                                ToolType.EXTRACT_FRAME -> onRunExtractFrame(uri, (durationMs * frameFrac).toLong())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text(stringResource(R.string.tool_export), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialSelectPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalClearRecColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) cs.primaryContainer else cs.surface,
        border = BorderStroke(1.dp, if (selected) cs.primary else extra.borderSubtle),
        modifier = Modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
            )
        }
    }
}
