package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * In-window video/audio player built on Media3 ExoPlayer + TextureView (no SurfaceView Z-order issues).
 * Includes a first-frame poster fallback and a clean custom horizontal scrub bar.
 */
@OptIn(UnstableApi::class)
@Composable
fun TextureVideoPlayer(
    uri: Uri,
    isAudioOnly: Boolean,
    modifier: Modifier = Modifier,
    playerHeight: Dp = 300.dp,
    autoPlay: Boolean = true,
    externalSeekMs: Long? = null,
    onSeekConsumed: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cs = MaterialTheme.colorScheme

    var isReady by remember(uri) { mutableStateOf(false) }
    var firstFrameRendered by remember(uri) { mutableStateOf(false) }
    var isPlaying by remember(uri) { mutableStateOf(false) }
    var positionMs by remember(uri) { mutableLongStateOf(0L) }
    var durationMs by remember(uri) { mutableLongStateOf(1L) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var errorText by remember(uri) { mutableStateOf<String?>(null) }
    var useSoftwareFallback by remember(uri) { mutableStateOf(false) }

    val exoPlayer = remember(uri, useSoftwareFallback) {
        val renderersFactory = DefaultRenderersFactory(ctx.applicationContext).apply {
            setEnableDecoderFallback(true)
            if (useSoftwareFallback) {
                setMediaCodecSelector(MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val all = MediaCodecUtil.getDecoderInfos(
                        mimeType,
                        requiresSecureDecoder,
                        requiresTunnelingDecoder
                    )
                    val software = all.filter { info ->
                        info.softwareOnly ||
                            info.name.startsWith("c2.android.", ignoreCase = true) ||
                            info.name.startsWith("OMX.google.", ignoreCase = true)
                    }
                    software.ifEmpty { all }
                })
            }
        }
        ExoPlayer.Builder(ctx.applicationContext, renderersFactory).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = autoPlay
            prepare()
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> {
                        isReady = true
                        durationMs = exoPlayer.duration.coerceAtLeast(1L)
                    }
                    Player.STATE_ENDED -> {
                        isPlaying = false
                        positionMs = durationMs
                    }
                    else -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onPlayerError(error: PlaybackException) {
                val msg = error.message.orEmpty()
                val isDecoderCapError =
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        msg.contains("NO_EXCEEDS_CAPABILITIES", ignoreCase = true) ||
                        msg.contains("MediaCodecVideoRenderer", ignoreCase = true)
                if (isDecoderCapError && !useSoftwareFallback) {
                    isReady = false
                    firstFrameRendered = false
                    errorText = null
                    useSoftwareFallback = true
                } else {
                    errorText = error.localizedMessage ?: "Playback error (${error.errorCode})"
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, isDragging) {
        while (isPlaying && !isDragging) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(durationMs.coerceAtLeast(1L))
            delay(150L)
        }
    }

    LaunchedEffect(exoPlayer, externalSeekMs) {
        val target = externalSeekMs ?: return@LaunchedEffect
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(1L))
        exoPlayer.seekTo(clamped)
        positionMs = clamped
        onSeekConsumed()
    }

    fun togglePlayPause() {
        if (!isReady) return
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED || positionMs >= durationMs - 250L) {
                exoPlayer.seekTo(0L)
                positionMs = 0L
            }
            exoPlayer.play()
        }
    }

    Column(modifier = modifier) {
        // Avoid Modifier.clip() directly around TextureView surface to prevent MIUI/HyperOS black compositing
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.Black,
            border = BorderStroke(1.dp, cs.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(playerHeight)
                .clickable(enabled = isReady && errorText == null) { togglePlayPause() }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!isAudioOnly) {
                    // Actual ExoPlayer TextureView (no hardware-layer clip wrapper)
                    AndroidView(
                        factory = { context ->
                            (LayoutInflater.from(context).inflate(R.layout.view_exo_player, null) as PlayerView).apply {
                                player = exoPlayer
                                keepScreenOn = true
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                        },
                        onRelease = { view ->
                            view.player = null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (firstFrameRendered) 1f else 0.99f)
                    )

                    // Show crisp video poster thumbnail while ExoPlayer decodes the first frame
                    if (!firstFrameRendered && errorText == null) {
                        VideoFrameThumbnail(
                            uri = uri,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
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
                } else if (!isReady) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                } else if (!isPlaying && !isAudioOnly) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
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
        }

        // Crisp Editorial Transport Controls with clean custom horizontal scrub bar
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = cs.surfaceVariant,
                border = BorderStroke(1.dp, cs.outline)
            ) {
                IconButton(
                    enabled = isReady && errorText == null,
                    onClick = { togglePlayPause() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = cs.onSurface
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                val fraction = if (isDragging) {
                    dragFraction
                } else {
                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
                CleanScrubBar(
                    fraction = fraction,
                    enabled = isReady && errorText == null,
                    onSeekChange = { f ->
                        isDragging = true
                        dragFraction = f
                    },
                    onSeekFinished = { f ->
                        val targetMs = (f * durationMs).toLong().coerceIn(0L, durationMs)
                        exoPlayer.seekTo(targetMs)
                        positionMs = targetMs
                        isDragging = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = FormatUtils.formatDuration(
                            if (isDragging) (dragFraction * durationMs).toLong() else positionMs
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatDuration(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanScrubBar(
    fraction: Float,
    enabled: Boolean,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val trackHeight = 5.dp
    val thumbSize = 14.dp
    var latestFraction by remember { mutableFloatStateOf(fraction) }

    BoxWithConstraints(
        modifier = modifier
            .height(28.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    latestFraction = f
                    onSeekChange(f)
                    onSeekFinished(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (offset.x / w).coerceIn(0f, 1f)
                        latestFraction = f
                        onSeekChange(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (change.position.x / w).coerceIn(0f, 1f)
                        latestFraction = f
                        onSeekChange(f)
                    },
                    onDragEnd = { onSeekFinished(latestFraction) },
                    onDragCancel = { onSeekFinished(latestFraction) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val maxW = maxWidth
        // Inactive rail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .background(cs.surfaceVariant, RoundedCornerShape(999.dp))
        )
        // Active progress rail
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(trackHeight)
                .background(cs.primary, RoundedCornerShape(999.dp))
        )
        // Crisp circular thumb
        val thumbOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            val usablePx = (maxW - thumbSize).toPx().coerceAtLeast(0f)
            (usablePx * fraction.coerceIn(0f, 1f)).roundToInt()
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetPx, 0) }
                .size(thumbSize)
                .background(cs.primary, CircleShape)
        )
    }
}

private val thumbnailCache = object : LruCache<String, Bitmap>(12 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

/**
 * Lightweight cached video frame thumbnail loader using MediaMetadataRetriever + LruCache.
 */
@Composable
fun VideoFrameThumbnail(
    uri: Uri,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit
) {
    val ctx = LocalContext.current
    val cacheKey = remember(uri) { uri.toString() }
    var bitmap by remember(cacheKey) { mutableStateOf(thumbnailCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            thumbnailCache.get(cacheKey)?.let { return@withContext it }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(ctx, uri)
                retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { src ->
                        val maxSide = 400
                        val ratio = minOf(maxSide.toFloat() / src.width, maxSide.toFloat() / src.height, 1f)
                        val scaled = if (ratio < 1f) {
                            Bitmap.createScaledBitmap(
                                src,
                                (src.width * ratio).toInt().coerceAtLeast(1),
                                (src.height * ratio).toInt().coerceAtLeast(1),
                                true
                            ).also { if (it !== src) src.recycle() }
                        } else src
                        thumbnailCache.put(cacheKey, scaled)
                        scaled
                    }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        bitmap = loaded
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        fallback()
    }
}
