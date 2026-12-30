package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.data.MediaStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Zero-bloat native Android media processing suite:
 * - Lossless fast Trim (MediaExtractor + MediaMuxer)
 * - Video to GIF (MediaMetadataRetriever + AnimatedGifEncoder)
 * - Audio Extractor (M4A remux)
 * - Frame Extractor (PNG snapshot)
 * - Lightweight H.264 Compressor (rescaled MediaCodec + MediaMuxer)
 */
class NativeMediaProcessor(
    private val context: Context,
    private val mediaStoreRepo: MediaStoreRepository
) {
    private fun timestamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    suspend fun getVideoDurationMs(uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }.getOrDefault(0L).also { runCatching { retriever.release() } }
    }

    suspend fun loadFrameThumbnail(uri: Uri, timeMs: Long, maxWidth: Int = 360): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null && frame.width > maxWidth) {
                    val ratio = maxWidth.toFloat() / frame.width.toFloat()
                    val h = (frame.height * ratio).toInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(frame, maxWidth, h, true)
                    if (scaled !== frame) frame.recycle()
                    scaled
                } else frame
            }.getOrNull().also { runCatching { retriever.release() } }
        }

    suspend fun trimVideo(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val outName = "Trim_${timestamp()}.mp4"
            val outUri = mediaStoreRepo.createVideoUri(outName) ?: error("Unable to create output file")
            val extractor = MediaExtractor()
            val outPfd = context.contentResolver.openFileDescriptor(outUri, "rw")
                ?: error("Unable to open output descriptor")
            val muxer = MediaMuxer(outPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            try {
                extractor.setDataSource(context, sourceUri, null)
                val trackMap = mutableMapOf<Int, Int>()
                var videoTrackIdx = -1
                var maxBufSize = 256 * 1024

                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                        extractor.selectTrack(i)
                        val muxIdx = muxer.addTrack(format)
                        trackMap[i] = muxIdx
                        if (mime.startsWith("video/")) {
                            videoTrackIdx = i
                            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                maxBufSize = maxOf(maxBufSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                            }
                        }
                    }
                }
                if (trackMap.isEmpty()) error("No media tracks found")

                muxer.start()
                val startUs = startMs.coerceAtLeast(0L) * 1000L
                val endUs = endMs.coerceAtLeast(startMs + 500L) * 1000L
                val totalUs = (endUs - startUs).coerceAtLeast(1L)
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                val buffer = ByteBuffer.allocate(maxBufSize)
                val info = MediaCodec.BufferInfo()
                var baseTimeUs = -1L

                while (true) {
                    coroutineContext.ensureActive()
                    val trackIdx = extractor.sampleTrackIndex
                    if (trackIdx < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime > endUs && trackIdx == videoTrackIdx) break
                    if (sampleTime < startUs && trackIdx == videoTrackIdx) {
                        extractor.advance()
                        continue
                    }
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break

                    if (baseTimeUs < 0L) baseTimeUs = sampleTime
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = (sampleTime - baseTimeUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags

                    trackMap[trackIdx]?.let { muxIdx ->
                        muxer.writeSampleData(muxIdx, buffer, info)
                    }
                    onProgress(((sampleTime - startUs).toFloat() / totalUs.toFloat()).coerceIn(0f, 1f))
                    extractor.advance()
                }
                onProgress(1f)
                mediaStoreRepo.finalizePending(outUri)
                outUri to outName
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(outUri, null, null) }
                throw e
            } finally {
                runCatching { muxer.stop() }
                runCatching { muxer.release() }
                runCatching { outPfd.close() }
                runCatching { extractor.release() }
            }
        }
    }

    suspend fun extractAudio(
        sourceUri: Uri,
        onProgress: (Float) -> Unit
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, sourceUri, null)
            var audioTrack = -1
            var durationUs = 1L
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationUs = fmt.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
                    }
                    break
                }
            }
            if (audioTrack < 0) {
                extractor.release()
                error("No audio track found in video")
            }

            val outName = "Audio_${timestamp()}.m4a"
            val outUri = mediaStoreRepo.createAudioUri(outName, "audio/mp4")
                ?: error("Unable to create audio file")
            val outPfd = context.contentResolver.openFileDescriptor(outUri, "rw")
                ?: error("Unable to open audio descriptor")
            val muxer = MediaMuxer(outPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            try {
                extractor.selectTrack(audioTrack)
                val muxTrack = muxer.addTrack(extractor.getTrackFormat(audioTrack))
                muxer.start()
                val buf = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                while (true) {
                    coroutineContext.ensureActive()
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) break
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(muxTrack, buf, info)
                    onProgress((extractor.sampleTime.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                    extractor.advance()
                }
                onProgress(1f)
                mediaStoreRepo.finalizePending(outUri)
                outUri to outName
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(outUri, null, null) }
                throw e
            } finally {
                runCatching { muxer.stop() }
                runCatching { muxer.release() }
                runCatching { outPfd.close() }
                runCatching { extractor.release() }
            }
        }
    }

    suspend fun extractFrame(
        sourceUri: Uri,
        timeMs: Long,
        onProgress: (Float) -> Unit
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.25f)
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, sourceUri)
                val bmp = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: error("Could not extract frame")
                onProgress(0.65f)
                val outName = "Frame_${timestamp()}.png"
                val outUri = mediaStoreRepo.createImageUri(outName, "image/png")
                    ?: error("Unable to create image file")
                context.contentResolver.openOutputStream(outUri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                bmp.recycle()
                mediaStoreRepo.finalizePending(outUri)
                onProgress(1f)
                outUri to outName
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    suspend fun convertToGif(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        fps: Int,
        targetWidth: Int,
        onProgress: (Float) -> Unit
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeFps = fps.coerceIn(4, 15)
            val safeEnd = endMs.coerceAtLeast(startMs + 500L).coerceAtMost(startMs + 15_000L)
            val retriever = MediaMetadataRetriever()
            val outName = "GIF_${timestamp()}.gif"
            val outUri = mediaStoreRepo.createImageUri(outName, "image/gif")
                ?: error("Unable to create GIF file")
            try {
                retriever.setDataSource(context, sourceUri)
                val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 360
                val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 640
                val ratio = targetWidth.toFloat() / srcW.coerceAtLeast(1).toFloat()
                val outW = targetWidth.coerceIn(160, 480)
                val outH = (srcH * ratio).toInt().coerceIn(120, 640)

                val stepMs = (1000L / safeFps).coerceAtLeast(66L)
                val totalFrames = (((safeEnd - startMs) / stepMs) + 1).toInt().coerceAtLeast(1)

                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    val encoder = AnimatedGifEncoder(os)
                    encoder.setFrameRate(safeFps)
                    encoder.start(outW, outH)
                    var idx = 0
                    var t = startMs
                    while (t <= safeEnd) {
                        coroutineContext.ensureActive()
                        val frame = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            encoder.addFrame(frame)
                            frame.recycle()
                        }
                        idx++
                        onProgress((idx.toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.99f))
                        t += stepMs
                    }
                    encoder.finish()
                } ?: error("Unable to open GIF stream")

                mediaStoreRepo.finalizePending(outUri)
                onProgress(1f)
                outUri to outName
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(outUri, null, null) }
                throw e
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    /**
     * Lightweight video compressor using MediaMetadataRetriever frames + hardware/software H.264 MediaCodec + MediaMuxer.
     */
    suspend fun compressVideo(
        sourceUri: Uri,
        qualityPercent: Int,
        onProgress: (Float) -> Unit
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            val outName = "Comp_${timestamp()}.mp4"
            val outUri = mediaStoreRepo.createVideoUri(outName) ?: error("Unable to create video file")
            val outPfd = context.contentResolver.openFileDescriptor(outUri, "rw")
                ?: error("Unable to open output descriptor")
            val muxer = MediaMuxer(outPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var encoder: MediaCodec? = null

            try {
                retriever.setDataSource(context, sourceUri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L
                val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
                val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
                val scale = when {
                    qualityPercent >= 75 -> 0.85f
                    qualityPercent >= 50 -> 0.65f
                    else -> 0.5f
                }
                val outW = makeEven((srcW * scale).toInt().coerceIn(320, 1080))
                val outH = makeEven((srcH * scale).toInt().coerceIn(320, 1920))
                val fps = if (qualityPercent >= 65) 24 else 18
                val bitrate = ((outW * outH * fps) * when {
                    qualityPercent >= 75 -> 0.10
                    qualityPercent >= 50 -> 0.065
                    else -> 0.04
                }).toInt().coerceIn(450_000, 6_000_000)

                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                }

                val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                encoder = codec
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()

                val info = MediaCodec.BufferInfo()
                var muxTrack = -1
                var muxStarted = false
                val frameStepUs = 1_000_000L / fps
                val totalFrames = ((durationMs * 1000L) / frameStepUs).toInt().coerceAtLeast(1)

                var fIdx = 0
                while (fIdx < totalFrames) {
                    coroutineContext.ensureActive()
                    val tUs = fIdx * frameStepUs
                    val rawBmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (rawBmp != null) {
                        val scaledBmp = if (rawBmp.width != outW || rawBmp.height != outH) {
                            Bitmap.createScaledBitmap(rawBmp, outW, outH, true)
                        } else rawBmp
                        val yuv = bitmapToNv21(scaledBmp, outW, outH)
                        if (scaledBmp !== rawBmp) scaledBmp.recycle()
                        rawBmp.recycle()

                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                inBuf.clear()
                                val count = minOf(inBuf.remaining(), yuv.size)
                                inBuf.put(yuv, 0, count)
                                codec.queueInputBuffer(inIdx, 0, count, tUs, 0)
                            }
                        }
                    }

                    var outIdx = codec.dequeueOutputBuffer(info, 5_000)
                    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (!muxStarted) {
                                muxTrack = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxStarted = true
                            }
                        } else if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && muxStarted && info.size > 0 &&
                                (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(muxTrack, outBuf, info)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                        }
                        outIdx = codec.dequeueOutputBuffer(info, 0)
                    }
                    fIdx++
                    onProgress((fIdx.toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.98f))
                }

                // Signal end of stream
                val eosIn = codec.dequeueInputBuffer(10_000)
                if (eosIn >= 0) {
                    codec.queueInputBuffer(eosIn, 0, 0, totalFrames * frameStepUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                var outIdx = codec.dequeueOutputBuffer(info, 10_000)
                while (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && muxStarted && info.size > 0 &&
                        (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        muxer.writeSampleData(muxTrack, outBuf, info)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    outIdx = codec.dequeueOutputBuffer(info, 5_000)
                }

                if (!muxStarted) error("Encoder did not produce video output")
                mediaStoreRepo.finalizePending(outUri)
                onProgress(1f)
                outUri to outName
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(outUri, null, null) }
                throw e
            } finally {
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                runCatching { muxer.stop() }
                runCatching { muxer.release() }
                runCatching { outPfd.close() }
                runCatching { retriever.release() }
            }
        }
    }

    private fun makeEven(v: Int): Int = if (v % 2 == 0) v else (v - 1).coerceAtLeast(2)

    private fun bitmapToNv21(bitmap: Bitmap, w: Int, h: Int): ByteArray {
        val argb = IntArray(w * h)
        bitmap.getPixels(argb, 0, w, 0, 0, w, h)
        val yuv = ByteArray(w * h * 3 / 2)
        var yIndex = 0
        var uvIndex = w * h
        var i = 0
        for (j in 0 until h) {
            for (k in 0 until w) {
                val color = argb[i++]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && k % 2 == 0 && uvIndex + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }
}
