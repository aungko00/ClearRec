package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Reliable in-dialog video player built on TextureView + MediaPlayer.
 * Fixes black-screen / audio-only playback caused by SurfaceView Z-ordering inside Compose Dialogs.
 */
@Composable
fun TextureVideoPlayer(
    uri: Uri,
    isAudioOnly: Boolean,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var player by remember(uri) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(uri) { mutableStateOf(false) }
    var isPlaying by remember(uri) { mutableStateOf(false) }
    var positionMs by remember(uri) { mutableIntStateOf(0) }
    var durationMs by remember(uri) { mutableIntStateOf(1) }
    var videoWidth by remember(uri) { mutableIntStateOf(0) }
    var videoHeight by remember(uri) { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var errorText by remember(uri) { mutableStateOf<String?>(null) }

    // Keep track of texture view reference for aspect-ratio transform
    var textureViewRef by remember(uri) { mutableStateOf<TextureView?>(null) }

    fun applyCenterFit(tv: TextureView?, vw: Int, vh: Int) {
        if (tv == null || vw <= 0 || vh <= 0 || tv.width <= 0 || tv.height <= 0) return
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        val scale = minOf(viewW / vw.toFloat(), viewH / vh.toFloat())
        val scaledW = vw * scale
        val scaledH = vh * scale
        val dx = (viewW - scaledW) / 2f
        val dy = (viewH - scaledH) / 2f
        val matrix = Matrix().apply {
            setScale(scaledW / viewW, scaledH / viewH)
            postTranslate(dx, dy)
        }
        tv.setTransform(matrix)
    }

    LaunchedEffect(player, isPlaying, isDragging) {
        while (player != null && isPlaying && !isDragging) {
            runCatching {
                positionMs = player?.currentPosition ?: 0
            }
            delay(200L)
        }
    }

    DisposableEffect(uri) {
        var surfaceRef: Surface? = null
        val mp = MediaPlayer()
        player = mp
        onDispose {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
            runCatching { surfaceRef?.release() }
            player = null
        }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0A0D12))
                .clickable(enabled = isPrepared) {
                    val mp = player ?: return@clickable
                    runCatching {
                        if (mp.isPlaying) {
                            mp.pause()
                            isPlaying = false
                        } else {
                            mp.start()
                            isPlaying = true
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (!isAudioOnly) {
                AndroidView(
                    factory = { context ->
                        TextureView(context).also { tv ->
                            textureViewRef = tv
                            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    val mp = player ?: return
                                    runCatching {
                                        mp.reset()
                                        mp.setSurface(Surface(st))
                                        mp.setDataSource(ctx, uri)
                                        mp.setOnVideoSizeChangedListener { _, w, h ->
                                            videoWidth = w
                                            videoHeight = h
                                            tv.post { applyCenterFit(tv, w, h) }
                                        }
                                        mp.setOnPreparedListener { ready ->
                                            durationMs = ready.duration.coerceAtLeast(1)
                                            videoWidth = ready.videoWidth
                                            videoHeight = ready.videoHeight
                                            tv.post { applyCenterFit(tv, ready.videoWidth, ready.videoHeight) }
                                            isPrepared = true
                                            ready.start()
                                            isPlaying = true
                                        }
                                        mp.setOnCompletionListener {
                                            isPlaying = false
                                            positionMs = durationMs
                                        }
                                        mp.setOnErrorListener { _, what, extra ->
                                            errorText = "Playback error ($what/$extra)"
                                            true
                                        }
                                        mp.prepareAsync()
                                    }.onFailure { e ->
                                        errorText = e.localizedMessage ?: "Cannot open video"
                                    }
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                                    applyCenterFit(tv, videoWidth, videoHeight)
                                }

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LaunchedEffect(uri) {
                    val mp = player ?: return@LaunchedEffect
                    runCatching {
                        mp.reset()
                        mp.setDataSource(ctx, uri)
                        mp.setOnPreparedListener { ready ->
                            durationMs = ready.duration.coerceAtLeast(1)
                            isPrepared = true
                            ready.start()
                            isPlaying = true
                        }
                        mp.setOnCompletionListener {
                            isPlaying = false
                            positionMs = durationMs
                        }
                        mp.prepareAsync()
                    }.onFailure { e ->
                        errorText = e.localizedMessage ?: "Cannot open audio"
                    }
                }
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(56.dp)
                )
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(16.dp)
                )
            } else if (!isPrepared) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(30.dp)
                )
            } else if (!isPlaying && !isAudioOnly) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }

        // Crisp Editorial Transport Controls
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = cs.surfaceVariant,
                border = BorderStroke(1.dp, cs.outline)
            ) {
                IconButton(
                    enabled = isPrepared,
                    onClick = {
                        val mp = player ?: return@IconButton
                        runCatching {
                            if (mp.isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                if (positionMs >= durationMs - 250) {
                                    mp.seekTo(0)
                                    positionMs = 0
                                }
                                mp.start()
                                isPlaying = true
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = cs.onSurface
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                val sliderVal = if (isDragging) dragFraction else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                Slider(
                    value = sliderVal,
                    enabled = isPrepared,
                    onValueChange = {
                        isDragging = true
                        dragFraction = it
                    },
                    onValueChangeFinished = {
                        val targetMs = (dragFraction * durationMs).toInt()
                        runCatching { player?.seekTo(targetMs) }
                        positionMs = targetMs
                        isDragging = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = cs.primary,
                        activeTrackColor = cs.primary,
                        inactiveTrackColor = cs.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = FormatUtils.formatDuration((if (isDragging) (dragFraction * durationMs) else positionMs.toFloat()).toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatDuration(durationMs.toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Lightweight cached video frame thumbnail loader using MediaMetadataRetriever.
 */
@Composable
fun VideoFrameThumbnail(
    uri: Uri,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit
) {
    val ctx = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(ctx, uri)
                retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { src ->
                        val maxSide = 240
                        val ratio = minOf(maxSide.toFloat() / src.width, maxSide.toFloat() / src.height, 1f)
                        if (ratio < 1f) {
                            Bitmap.createScaledBitmap(
                                src,
                                (src.width * ratio).toInt().coerceAtLeast(1),
                                (src.height * ratio).toInt().coerceAtLeast(1),
                                true
                            ).also { if (it !== src) src.recycle() }
                        } else src
                    }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        fallback()
    }
}
