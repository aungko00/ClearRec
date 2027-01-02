package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.Surface
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Stamps the low bottom-right ClearRec frosted pill watermark directly into a saved MP4
 * using hardware MediaCodec + EGL14/GLES20 while keeping audio track losslessly copied.
 * This lets ClearRec hide the watermark completely on screen during recording and still
 * deliver a cleanly watermarked video right after recording stops.
 */
object VideoWatermarkProcessor {

    private const val TIMEOUT_US = 10_000L

    private const val VERTEX_SHADER_VIDEO = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uSTMatrix;
        attribute vec4 aPosition;
        attribute vec4 aTextureCoord;
        varying vec2 vTextureCoord;
        void main() {
            gl_Position = uMVPMatrix * aPosition;
            vTextureCoord = (uSTMatrix * aTextureCoord).xy;
        }
    """

    private const val FRAGMENT_SHADER_VIDEO = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 vTextureCoord;
        uniform samplerExternalOES sTexture;
        void main() {
            gl_FragColor = texture2D(sTexture, vTextureCoord);
        }
    """

    private const val VERTEX_SHADER_OVERLAY = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = aTexCoord;
        }
    """

    private const val FRAGMENT_SHADER_OVERLAY = """
        precision mediump float;
        varying vec2 vTexCoord;
        uniform sampler2D uTexture;
        void main() {
            gl_FragColor = texture2D(uTexture, vTexCoord);
        }
    """

    private val FULL_QUAD_COORDS = floatArrayOf(
        -1f, -1f, 0f, 0f, 0f,
         1f, -1f, 0f, 1f, 0f,
        -1f,  1f, 0f, 0f, 1f,
         1f,  1f, 0f, 1f, 1f
    )

    suspend fun burnWatermarkInPlace(
        context: Context,
        videoUri: Uri,
        label: String = "ClearRec",
        bitrateBps: Int = 10_000_000,
        fps: Int = 30
    ): Boolean = withContext(Dispatchers.IO) {
        val tempOut = File(context.cacheDir, "wm_${System.currentTimeMillis()}.mp4")
        try {
            val ok = renderWatermarkedMp4(
                context = context,
                sourceUri = videoUri,
                outputFile = tempOut,
                label = label.trim().ifBlank { "ClearRec" },
                fallbackBitrate = bitrateBps,
                fallbackFps = fps
            )
            if (!ok || !tempOut.exists() || tempOut.length() <= 1024L) {
                return@withContext false
            }
            val copied = runCatching {
                context.contentResolver.openOutputStream(videoUri, "wt")?.use { out ->
                    tempOut.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: return@runCatching false
                true
            }.getOrDefault(false)
            copied
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { tempOut.delete() }
        }
    }

    private fun renderWatermarkedMp4(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        label: String,
        fallbackBitrate: Int,
        fallbackFps: Int
    ): Boolean {
        val retriever = MediaMetadataRetriever()
        var rotationDeg = 0
        try {
            retriever.setDataSource(context, sourceUri)
            rotationDeg = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var eglHelper: EglWatermarkRenderer? = null
        var decoderSurface: Surface? = null
        var outputSurfaceTexture: SurfaceTexture? = null
        var muxerStarted = false

        try {
            extractor.setDataSource(context, sourceUri, null)
            var videoTrackIdx = -1
            var audioTrackIdx = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrackIdx < 0) {
                    videoTrackIdx = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/") && audioTrackIdx < 0) {
                    audioTrackIdx = i
                    audioFormat = fmt
                }
            }
            if (videoTrackIdx < 0 || videoFormat == null) return false

            val rawW = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            val rawH = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val outW = makeEven(rawW)
            val outH = makeEven(rawH)
            val inMime = videoFormat.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
            val targetFps = if (videoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                videoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(24, 60)
            } else {
                fallbackFps.coerceIn(24, 60)
            }
            val targetBitrate = if (videoFormat.containsKey(MediaFormat.KEY_BIT_RATE)) {
                videoFormat.getInteger(MediaFormat.KEY_BIT_RATE).coerceIn(2_000_000, 24_000_000)
            } else {
                fallbackBitrate.coerceIn(2_000_000, 24_000_000)
            }

            // Configure H.264 encoder with surface input
            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encoderInputSurface = encoder.createInputSurface()
            encoder.start()

            // Set up EGL + GLES20 watermark compositor bound to encoder's input Surface
            val wmBitmap = createWatermarkBitmap(context, outW, outH, label)
            eglHelper = EglWatermarkRenderer(encoderInputSurface, outW, outH, wmBitmap)
            wmBitmap.recycle()

            val texId = eglHelper.videoTextureId
            outputSurfaceTexture = SurfaceTexture(texId)
            val frameSync = FrameSync(outputSurfaceTexture)
            decoderSurface = Surface(outputSurfaceTexture)

            // Configure video decoder targeting our GL SurfaceTexture
            extractor.selectTrack(videoTrackIdx)
            decoder = MediaCodec.createDecoderByType(inMime)
            decoder.configure(videoFormat, decoderSurface, null, 0)
            decoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotationDeg != 0) {
                muxer.setOrientationHint(rotationDeg)
            }
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            val pendingAudioPending = audioTrackIdx >= 0 && audioFormat != null

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decodeDone = false
            var encodeDone = false

            while (!encodeDone) {
                // Feed video decoder input
                if (!inputDone) {
                    val inBufIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inBufIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inBufIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(
                                    inBufIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inBufIdx, 0, sampleSize, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                // Drain video decoder -> render frame + bottom-right watermark -> encoder input
                if (!decodeDone) {
                    val decStatus = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        decStatus == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        decStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                        decStatus >= 0 -> {
                            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            val doRender = bufferInfo.size > 0
                            decoder.releaseOutputBuffer(decStatus, doRender)
                            if (doRender) {
                                if (frameSync.awaitNewImage(2500L)) {
                                    eglHelper.drawFrame(outputSurfaceTexture)
                                    eglHelper.setPresentationTime(bufferInfo.presentationTimeUs * 1000L)
                                    eglHelper.swapBuffers()
                                }
                            }
                            if (isEos) {
                                decodeDone = true
                                encoder.signalEndOfInputStream()
                            }
                        }
                    }
                }

                // Drain video encoder -> muxer
                var draining = true
                while (draining) {
                    val encStatus = encoder.dequeueOutputBuffer(bufferInfo, if (decodeDone) TIMEOUT_US else 0L)
                    when {
                        encStatus == MediaCodec.INFO_TRY_AGAIN_LATER -> draining = false
                        encStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = muxer.addTrack(encoder.outputFormat)
                                if (pendingAudioPending && audioFormat != null) {
                                    muxAudioTrack = muxer.addTrack(audioFormat)
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encStatus >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(encStatus)
                            if (outBuf != null && muxerStarted && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(muxVideoTrack, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(encStatus, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encodeDone = true
                                draining = false
                            }
                        }
                    }
                }
            }

            // Copy original audio track losslessly after video finishes (perfect sync, zero audio re-encode)
            if (muxerStarted && muxAudioTrack >= 0 && audioTrackIdx >= 0) {
                val audioExtractor = MediaExtractor()
                try {
                    audioExtractor.setDataSource(context, sourceUri, null)
                    audioExtractor.selectTrack(audioTrackIdx)
                    val audioBuf = ByteBuffer.allocate(256 * 1024)
                    val audioInfo = MediaCodec.BufferInfo()
                    while (true) {
                        val size = audioExtractor.readSampleData(audioBuf, 0)
                        if (size < 0) break
                        audioInfo.offset = 0
                        audioInfo.size = size
                        audioInfo.presentationTimeUs = audioExtractor.sampleTime.coerceAtLeast(0L)
                        audioInfo.flags = audioExtractor.sampleFlags
                        muxer.writeSampleData(muxAudioTrack, audioBuf, audioInfo)
                        audioExtractor.advance()
                    }
                } finally {
                    runCatching { audioExtractor.release() }
                }
            }

            return muxerStarted
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { decoderSurface?.release() }
            runCatching { outputSurfaceTexture?.release() }
            runCatching { eglHelper?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun makeEven(v: Int): Int = if (v % 2 == 0) v else (v - 1).coerceAtLeast(2)

    private fun createWatermarkBitmap(context: Context, videoW: Int, videoH: Int, label: String): Bitmap {
        val shortSide = minOf(videoW, videoH).toFloat().coerceAtLeast(360f)
        val scale = (shortSide / 1080f).coerceIn(0.45f, 1.8f)

        val padStart = 18f * scale
        val padEnd = 30f * scale
        val padVert = 11f * scale
        val iconSize = 52f * scale
        val gap = 16f * scale
        val textSizePx = 30f * scale

        val brandFont = runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(244, 255, 255, 255)
            textSize = textSizePx
            typeface = Typeface.create(brandFont, Typeface.BOLD)
            letterSpacing = 0.04f
            setShadowLayer(4f * scale, 0f, 2f * scale, Color.argb(145, 0, 0, 0))
        }
        val textWidth = textPaint.measureText(label)
        val pillW = (padStart + iconSize + gap + textWidth + padEnd).toInt().coerceAtLeast(64)
        val pillH = (iconSize + padVert * 2f).toInt().coerceAtLeast(32)

        val bmp = Bitmap.createBitmap(pillW, pillH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(2f * scale, 2f * scale, pillW - 2f * scale, pillH - 2f * scale)
        val radius = pillH / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(156, 14, 20, 30)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(122, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = (2.2f * scale).coerceAtLeast(1.5f)
        }
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        // Draw circular ClearRec icon
        val iconLeft = padStart
        val iconTop = (pillH - iconSize) / 2f
        val iconDrawable: Drawable? = ContextCompat.getDrawable(context, R.drawable.clearrec_icon_fg_1798633336756)
        if (iconDrawable != null) {
            val saveCount = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addOval(RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize), android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            iconDrawable.setBounds(
                iconLeft.toInt(),
                iconTop.toInt(),
                (iconLeft + iconSize).toInt(),
                (iconTop + iconSize).toInt()
            )
            iconDrawable.draw(canvas)
            canvas.restoreToCount(saveCount)
        }

        val fm = textPaint.fontMetrics
        val baseline = pillH / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, padStart + iconSize + gap, baseline, textPaint)
        return bmp
    }

    private class FrameSync(private val surfaceTexture: SurfaceTexture) :
        SurfaceTexture.OnFrameAvailableListener {
        private val lock = Object()
        private var available = false

        init {
            surfaceTexture.setOnFrameAvailableListener(this)
        }

        override fun onFrameAvailable(st: SurfaceTexture?) {
            synchronized(lock) {
                available = true
                lock.notifyAll()
            }
        }

        fun awaitNewImage(timeoutMs: Long): Boolean {
            synchronized(lock) {
                val deadline = System.currentTimeMillis() + timeoutMs
                while (!available) {
                    val remaining = deadline - System.currentTimeMillis()
                    if (remaining <= 0L) return false
                    try {
                        lock.wait(remaining)
                    } catch (_: InterruptedException) {
                        return false
                    }
                }
                available = false
            }
            surfaceTexture.updateTexImage()
            return true
        }
    }

    private class EglWatermarkRenderer(
        outputSurface: Surface,
        videoW: Int,
        videoH: Int,
        watermarkBitmap: Bitmap
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        private val videoProgram: Int
        private val overlayProgram: Int
        val videoTextureId: Int
        private val overlayTextureId: Int

        private val videoQuad: FloatBuffer
        private val overlayQuad: FloatBuffer
        private val mvpMatrix = FloatArray(16)
        private val stMatrix = FloatArray(16)

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

            val configAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1, // EGL_RECORDABLE_ANDROID
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val config = configs[0] ?: error("No EGLConfig found")

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, outputSurface, surfAttribs, 0)
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

            Matrix.setIdentityM(mvpMatrix, 0)
            Matrix.setIdentityM(stMatrix, 0)

            videoProgram = createProgram(VERTEX_SHADER_VIDEO, FRAGMENT_SHADER_VIDEO)
            overlayProgram = createProgram(VERTEX_SHADER_OVERLAY, FRAGMENT_SHADER_OVERLAY)

            val textures = IntArray(2)
            GLES20.glGenTextures(2, textures, 0)
            videoTextureId = textures[0]
            overlayTextureId = textures[1]

            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, watermarkBitmap, 0)

            videoQuad = floatBufferOf(FULL_QUAD_COORDS)

            // Position watermark VERY LOW in the bottom-right corner
            val shortSide = minOf(videoW, videoH).toFloat().coerceAtLeast(360f)
            val marginPx = (shortSide * 0.022f).coerceAtLeast(10f)
            val wFrac = watermarkBitmap.width.toFloat() / videoW.toFloat()
            val hFrac = watermarkBitmap.height.toFloat() / videoH.toFloat()
            val mxFrac = marginPx / videoW.toFloat()
            val myFrac = marginPx / videoH.toFloat()

            val right = 1f - 2f * mxFrac
            val left = right - 2f * wFrac
            val bottom = -1f + 2f * myFrac
            val top = bottom + 2f * hFrac

            // Flip V texture coordinates (Android Bitmap origin is top-left, GL origin is bottom-left)
            overlayQuad = floatBufferOf(
                floatArrayOf(
                    left,  bottom, 0f, 1f,
                    right, bottom, 1f, 1f,
                    left,  top,    0f, 0f,
                    right, top,    1f, 0f
                )
            )
        }

        fun drawFrame(surfaceTexture: SurfaceTexture) {
            surfaceTexture.getTransformMatrix(stMatrix)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            // 1. Draw decoded video frame
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUseProgram(videoProgram)
            val vPos = GLES20.glGetAttribLocation(videoProgram, "aPosition")
            val vTex = GLES20.glGetAttribLocation(videoProgram, "aTextureCoord")
            val uMvp = GLES20.glGetUniformLocation(videoProgram, "uMVPMatrix")
            val uSt = GLES20.glGetUniformLocation(videoProgram, "uSTMatrix")

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)

            videoQuad.position(0)
            GLES20.glVertexAttribPointer(vPos, 3, GLES20.GL_FLOAT, false, 20, videoQuad)
            GLES20.glEnableVertexAttribArray(vPos)
            videoQuad.position(3)
            GLES20.glVertexAttribPointer(vTex, 2, GLES20.GL_FLOAT, false, 20, videoQuad)
            GLES20.glEnableVertexAttribArray(vTex)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uSt, 1, false, stMatrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            // 2. Alpha-blend crisp bottom-right ClearRec watermark pill
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glUseProgram(overlayProgram)
            val oPos = GLES20.glGetAttribLocation(overlayProgram, "aPosition")
            val oTex = GLES20.glGetAttribLocation(overlayProgram, "aTexCoord")
            val uTex = GLES20.glGetUniformLocation(overlayProgram, "uTexture")

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
            GLES20.glUniform1i(uTex, 0)

            overlayQuad.position(0)
            GLES20.glVertexAttribPointer(oPos, 2, GLES20.GL_FLOAT, false, 16, overlayQuad)
            GLES20.glEnableVertexAttribArray(oPos)
            overlayQuad.position(2)
            GLES20.glVertexAttribPointer(oTex, 2, GLES20.GL_FLOAT, false, 16, overlayQuad)
            GLES20.glEnableVertexAttribArray(oTex)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun setPresentationTime(nanos: Long) {
            android.opengl.EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nanos)
        }

        fun swapBuffers() {
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }

        private fun createProgram(vs: String, fs: String): Int {
            val vShader = loadShader(GLES20.GL_VERTEX_SHADER, vs)
            val fShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fs)
            return GLES20.glCreateProgram().also { p ->
                GLES20.glAttachShader(p, vShader)
                GLES20.glAttachShader(p, fShader)
                GLES20.glLinkProgram(p)
            }
        }

        private fun loadShader(type: Int, src: String): Int =
            GLES20.glCreateShader(type).also { s ->
                GLES20.glShaderSource(s, src)
                GLES20.glCompileShader(s)
            }

        private fun floatBufferOf(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(data)
                    position(0)
                }
    }
}
