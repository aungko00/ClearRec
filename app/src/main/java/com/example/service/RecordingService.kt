package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AudioSourceMode
import com.example.data.FacecamShape
import com.example.data.FormatUtils
import com.example.data.MediaStoreRepository
import com.example.data.OrientationMode
import com.example.data.RecordingSessionState
import com.example.data.ResolutionOption
import com.example.media.VideoWatermarkProcessor
import com.example.util.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

/**
 * Foreground service implementing Android 14-16 compliant MediaProjection screen recording,
 * pause/resume, live screenshot snapshot, shake-to-stop, stop-on-screen-off, floating controls,
 * brush overlay, and facecam PiP.
 */
class RecordingService : Service(), SensorEventListener {

    companion object {
        const val ACTION_START = "com.aistudio.clearrec.START"
        const val ACTION_STOP = "com.aistudio.clearrec.STOP"
        const val ACTION_PAUSE_RESUME = "com.aistudio.clearrec.PAUSE_RESUME"
        const val ACTION_SNAPSHOT = "com.aistudio.clearrec.SNAPSHOT"
        const val ACTION_TOGGLE_BRUSH = "com.aistudio.clearrec.TOGGLE_BRUSH"
        const val ACTION_TOGGLE_FACECAM = "com.aistudio.clearrec.TOGGLE_FACECAM"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_RESOLUTION = "resolution"
        const val EXTRA_FPS = "fps"
        const val EXTRA_BITRATE_MBPS = "bitrate_mbps"
        const val EXTRA_USE_HEVC = "use_hevc"
        const val EXTRA_ORIENTATION = "orientation"
        const val EXTRA_AUDIO_SOURCE = "audio_source"
        const val EXTRA_AUDIO_BITRATE = "audio_bitrate"
        const val EXTRA_FLOATING = "floating"
        const val EXTRA_HIDE_FLOATING = "hide_floating"
        const val EXTRA_FLOATING_OPACITY = "floating_opacity"
        const val EXTRA_FACECAM = "facecam"
        const val EXTRA_FACECAM_SHAPE = "facecam_shape"
        const val EXTRA_BRUSH = "brush"
        const val EXTRA_SHAKE_STOP = "shake_stop"
        const val EXTRA_STOP_SCREEN_OFF = "stop_screen_off"
        const val EXTRA_PREFIX = "prefix"
        const val EXTRA_LANGUAGE_TAG = "language_tag"
        const val EXTRA_WATERMARK_ENABLED = "watermark_enabled"
        const val EXTRA_WATERMARK_TEXT = "watermark_text"

        private const val CHANNEL_ID = "clearrec_recording"
        private const val NOTIF_ID = 4102
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var mediaStoreRepo: MediaStoreRepository
    private lateinit var notificationManager: NotificationManager
    private var uiContext: Context = this

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recorderSurface: Surface? = null
    private var outputUri: Uri? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputDisplayName: String = "ClearRec.mp4"
    private var wakeLock: PowerManager.WakeLock? = null

    private var floatingManager: FloatingControlManager? = null
    private var brushManager: BrushOverlayManager? = null
    private var facecamManager: FacecamOverlayManager? = null
    private var watermarkManager: WatermarkOverlayManager? = null

    private var sensorManager: SensorManager? = null
    private var floatingAllowed = true
    private var hideFloatingWhileRecording = false
    private var floatingOpacity = 0.92f
    private var brushAllowed = false
    private var facecamAllowed = false
    private var watermarkEnabled = true
    private var watermarkText = "ClearRec"
    private var activeSpecLine = "1080p · 60 FPS"
    private var shakeEnabled = false
    private var lastShakeMs = 0L
    private var stopOnScreenOff = true
    private var screenOffRegistered = false
    private var shakeRegistered = false
    private var facecamShape = FacecamShape.CIRCLE

    private var timerJob: Job? = null
    private var elapsedMs = 0L
    private var lastTickMs = 0L
    private var isPaused = false
    private var isCapturingSnapshot = false
    private var videoBitrateBps = 12_000_000
    private var captureWidth = 1080
    private var captureHeight = 1920
    private var captureDpi = 420
    private var activeFps = 60
    private var isStopping = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && stopOnScreenOff) {
                stopRecording()
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post { stopRecording() }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                // Keep virtual display synced only when matching recorder orientation
                val matchesOrientation = (width >= height) == (captureWidth >= captureHeight)
                if (matchesOrientation && !isCapturingSnapshot) {
                    runCatching { virtualDisplay?.resize(captureWidth, captureHeight, captureDpi) }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        uiContext = this
        mediaStoreRepo = MediaStoreRepository(this)
        notificationManager = getSystemService(NotificationManager::class.java)
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> stopRecording()
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_SNAPSHOT -> captureSnapshot()
            ACTION_TOGGLE_BRUSH -> toggleBrush()
            ACTION_TOGGLE_FACECAM -> toggleFacecam()
        }
        return START_NOT_STICKY
    }

    private fun showToast(resId: Int) {
        mainHandler.post {
            Toast.makeText(applicationContext, uiContext.getString(resId), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showToastText(text: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleStart(intent: Intent) {
        if (RecordingStateHolder.isRecordingActive) return
        isStopping = false

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            RecordingStateHolder.updateState(RecordingSessionState.Error(getString(R.string.studio_capture_error)))
            stopSelf()
            return
        }

        val langTag = intent.getStringExtra(EXTRA_LANGUAGE_TAG).orEmpty().ifBlank { "en" }
        uiContext = LocaleHelper.wrapContext(this, langTag)

        val audioMode = runCatching {
            AudioSourceMode.valueOf(intent.getStringExtra(EXTRA_AUDIO_SOURCE) ?: AudioSourceMode.MIC.name)
        }.getOrDefault(AudioSourceMode.MIC)
        val wantFacecam = intent.getBooleanExtra(EXTRA_FACECAM, false)
        val wantBrush = intent.getBooleanExtra(EXTRA_BRUSH, false)
        floatingAllowed = intent.getBooleanExtra(EXTRA_FLOATING, true)
        hideFloatingWhileRecording = intent.getBooleanExtra(EXTRA_HIDE_FLOATING, false)
        floatingOpacity = intent.getFloatExtra(EXTRA_FLOATING_OPACITY, 0.92f).coerceIn(0.35f, 1.0f)
        facecamAllowed = wantFacecam
        brushAllowed = wantBrush
        watermarkEnabled = true // Always locked ON
        watermarkText = intent.getStringExtra(EXTRA_WATERMARK_TEXT).orEmpty().ifBlank { "ClearRec" }
        facecamShape = runCatching {
            FacecamShape.valueOf(intent.getStringExtra(EXTRA_FACECAM_SHAPE) ?: FacecamShape.CIRCLE.name)
        }.getOrDefault(FacecamShape.CIRCLE)
        shakeEnabled = intent.getBooleanExtra(EXTRA_SHAKE_STOP, false)
        stopOnScreenOff = intent.getBooleanExtra(EXTRA_STOP_SCREEN_OFF, true)

        val micGranted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val useMic = (audioMode == AudioSourceMode.MIC || audioMode == AudioSourceMode.INTERNAL_AND_MIC) && micGranted
        // Declare camera FGS type whenever permission is granted so toggling Facecam mid-recording works on Android 14+
        val allowCamFgs = camGranted

        startCompliantForeground(useMic = useMic, useCam = allowCamFgs)

        val resolution = runCatching {
            ResolutionOption.valueOf(intent.getStringExtra(EXTRA_RESOLUTION) ?: ResolutionOption.P1080.name)
        }.getOrDefault(ResolutionOption.P1080)
        val fps = intent.getIntExtra(EXTRA_FPS, 60).coerceIn(24, 120)
        activeFps = fps
        val bitrateMbps = intent.getIntExtra(EXTRA_BITRATE_MBPS, 12).coerceIn(2, 40)
        val useHevc = intent.getBooleanExtra(EXTRA_USE_HEVC, false)
        val orientation = runCatching {
            OrientationMode.valueOf(intent.getStringExtra(EXTRA_ORIENTATION) ?: OrientationMode.AUTO.name)
        }.getOrDefault(OrientationMode.AUTO)
        val audioBitrateKbps = intent.getIntExtra(EXTRA_AUDIO_BITRATE, 128)
        val prefix = intent.getStringExtra(EXTRA_PREFIX).orEmpty().ifBlank { "ClearRec" }

        videoBitrateBps = bitrateMbps * 1_000_000
        activeSpecLine = "${resolution.label} · $fps FPS · ${if (useHevc) "HEVC" else "H.264"}"

        // Read live display bounds and rotation via DisplayManager (no black pillarbox bars!)
        val (screenW, screenH, dpi) = queryDisplayBounds()
        val displayRotation = getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val isPhysicallyLandscape = (screenW > screenH) ||
            displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270

        captureDpi = dpi
        val targetLandscape = when (orientation) {
            OrientationMode.LANDSCAPE -> {
                if (!isPhysicallyLandscape) {
                    showToast(R.string.toast_rotate_landscape)
                }
                true
            }
            OrientationMode.PORTRAIT -> false
            OrientationMode.AUTO -> isPhysicallyLandscape
        }
        val baseShort = minOf(screenW, screenH).coerceAtLeast(480)
        val baseLong = maxOf(screenW, screenH).coerceAtLeast(640)
        val shortCap = resolution.shortSide.toFloat()
        // Keep tall 20:9+ displays within standard 1080p/720p/1440p hardware decoder bounds
        val longCap = when (resolution) {
            ResolutionOption.P480 -> 960f
            ResolutionOption.P720 -> 1600f
            ResolutionOption.P1080 -> 1920f
            ResolutionOption.P1440 -> 2560f
        }
        val scale = minOf(shortCap / baseShort.toFloat(), longCap / baseLong.toFloat(), 1f)
        val desiredShort = floorMultipleOf16((baseShort * scale).toInt())
        val desiredLong = floorMultipleOf16((baseLong * scale).toInt())
        val rawW = if (targetLandscape) desiredLong else desiredShort
        val rawH = if (targetLandscape) desiredShort else desiredLong
        val mime = if (useHevc && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            MediaFormat.MIMETYPE_VIDEO_HEVC
        } else {
            MediaFormat.MIMETYPE_VIDEO_AVC
        }
        val (resolvedW, resolvedH) = resolveSupportedVideoSize(mime, rawW, rawH)
        captureWidth = if (targetLandscape) maxOf(resolvedW, resolvedH) else minOf(resolvedW, resolvedH)
        captureHeight = if (targetLandscape) minOf(resolvedW, resolvedH) else maxOf(resolvedW, resolvedH)

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        outputDisplayName = "${prefix}_${stamp}.mp4"
        val uri = mediaStoreRepo.createVideoUri(outputDisplayName, "video/mp4")
        if (uri == null) {
            RecordingStateHolder.updateState(RecordingSessionState.Error(uiContext.getString(R.string.studio_capture_error)))
            stopSelf()
            return
        }
        outputUri = uri

        try {
            val mpManager = getSystemService(MediaProjectionManager::class.java)
            val projection = mpManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection returned null")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val pfd = contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Unable to open output descriptor")
            outputPfd = pfd

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            if (useMic) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(
                if (useHevc && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    MediaRecorder.VideoEncoder.HEVC
                } else {
                    MediaRecorder.VideoEncoder.H264
                }
            )
            recorder.setVideoSize(captureWidth, captureHeight)
            recorder.setVideoFrameRate(fps)
            recorder.setVideoEncodingBitRate(videoBitrateBps)
            if (useMic) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(audioBitrateKbps * 1000)
                recorder.setAudioSamplingRate(44100)
            }
            recorder.setOutputFile(pfd.fileDescriptor)
            recorder.prepare()
            mediaRecorder = recorder

            val surface = recorder.surface
            recorderSurface = surface

            virtualDisplay = projection.createVirtualDisplay(
                "ClearRecDisplay",
                captureWidth,
                captureHeight,
                captureDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                mainHandler
            )

            recorder.start()
            acquireWakeLock()
            registerReceiversAndSensors()

            RecordingStateHolder.activeServiceActions = ActiveRecordingActions(
                pauseResume = { mainHandler.post { togglePauseResume() } },
                stop = { mainHandler.post { stopRecording() } },
                snapshot = { mainHandler.post { captureSnapshot() } },
                toggleBrush = { mainHandler.post { toggleBrush() } },
                toggleFacecam = { mainHandler.post { toggleFacecam() } },
                applyLiveConfig = { cfg -> mainHandler.post { applyLiveConfig(cfg) } }
            )

            // Strictly apply overlays according to Quick Controls & Settings ON/OFF state
            val canOverlay = Settings.canDrawOverlays(this)
            if (canOverlay && floatingAllowed && !hideFloatingWhileRecording) {
                ensureFloatingShown()
            }
            if (facecamAllowed) {
                if (!canOverlay) {
                    showToast(R.string.toast_overlay_required)
                } else if (!camGranted) {
                    showToast(R.string.toast_camera_required)
                } else {
                    facecamManager = FacecamOverlayManager(uiContext) { err ->
                        showToastText(err)
                    }.also { it.show(facecamShape) }
                }
            }
            // Watermark is hidden from screen during recording and stamped low bottom-right when saving.
            watermarkManager?.hide()
            watermarkManager = null
            // Brush stays ready as a button on the Floating Pill & Live Card when enabled; tapping opens canvas.

            elapsedMs = 0L
            isPaused = false
            lastTickMs = System.currentTimeMillis()
            syncRecordingState()
            startTimerLoop()
        } catch (e: Exception) {
            cleanupResources(saveOutput = false)
            RecordingStateHolder.updateState(
                RecordingSessionState.Error(e.localizedMessage ?: uiContext.getString(R.string.studio_capture_error))
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startCompliantForeground(useMic: Boolean, useCam: Boolean) {
        val notification = buildNotification(isPaused = false, elapsedText = "00:00")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (useMic) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (useCam) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            startForeground(NOTIF_ID, notification, types)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                delay(500L)
                if (!isPaused) {
                    val now = System.currentTimeMillis()
                    elapsedMs += (now - lastTickMs).coerceAtLeast(0L)
                    lastTickMs = now
                } else {
                    lastTickMs = System.currentTimeMillis()
                }
                val text = FormatUtils.formatDuration(elapsedMs)
                floatingManager?.updateStatus(text, isPaused)
                notificationManager.notify(NOTIF_ID, buildNotification(isPaused, text))
                syncRecordingState()
            }
        }
    }

    private fun ensureFloatingShown() {
        val manager = floatingManager ?: FloatingControlManager(
            context = uiContext,
            onPauseResume = { mainHandler.post { togglePauseResume() } },
            onStop = { mainHandler.post { stopRecording() } },
            onSnapshot = { mainHandler.post { captureSnapshot() } },
            onToggleBrush = { mainHandler.post { toggleBrush() } },
            onToggleFacecam = { mainHandler.post { toggleFacecam() } },
            onDismiss = { floatingManager?.hide() }
        ).also { floatingManager = it }

        manager.show(
            opacity = floatingOpacity,
            showBrush = brushAllowed,
            showFacecam = facecamAllowed,
            brushActive = brushManager?.isShowing == true,
            facecamActive = facecamManager?.isShowing == true
        )
    }

    private fun applyLiveConfig(cfg: com.example.data.RecordingConfig) {
        floatingAllowed = cfg.floatingEnabled
        hideFloatingWhileRecording = cfg.hideFloatingWhileRecording
        floatingOpacity = cfg.floatingOpacity.coerceIn(0.35f, 1.0f)
        brushAllowed = cfg.brushEnabled
        facecamAllowed = cfg.facecamEnabled
        facecamShape = cfg.facecamShape
        watermarkEnabled = true // Always locked ON
        watermarkText = cfg.watermarkText.ifBlank { "ClearRec" }
        shakeEnabled = cfg.shakeToStop
        stopOnScreenOff = cfg.stopOnScreenOff
        uiContext = LocaleHelper.wrapContext(this, cfg.languageTag)

        val canOverlay = Settings.canDrawOverlays(this)

        // Strictly close Brush overlay if disabled
        if (!brushAllowed && brushManager?.isShowing == true) {
            brushManager?.hide()
            brushManager = null
        }

        // Strictly close Facecam overlay if disabled, or update shape live if open
        if (!facecamAllowed && facecamManager?.isShowing == true) {
            facecamManager?.hide()
            facecamManager = null
        } else if (facecamAllowed && facecamManager?.isShowing == true) {
            facecamManager?.show(facecamShape)
        }

        // Strictly show/update/hide Floating Pill
        if (canOverlay && floatingAllowed && !hideFloatingWhileRecording) {
            ensureFloatingShown()
            floatingManager?.updateFeatures(
                opacity = floatingOpacity,
                showBrush = brushAllowed,
                showFacecam = facecamAllowed,
                brushActive = brushManager?.isShowing == true,
                facecamActive = facecamManager?.isShowing == true
            )
        } else {
            floatingManager?.hide()
        }

        // Keep watermark hidden on screen while recording; it is burned into the saved MP4 after stopping.
        watermarkManager?.hide()
        watermarkManager = null

        // Strictly sync Shake-to-Stop sensor listener
        syncShakeListener()

        syncRecordingState()
    }

    private fun syncRecordingState() {
        val estBytes = ((elapsedMs / 1000.0) * (videoBitrateBps / 8.0)).toLong()
        val brushOpen = brushManager?.isShowing == true
        val facecamOpen = facecamManager?.isShowing == true
        floatingManager?.updateFeatures(
            opacity = floatingOpacity,
            showBrush = brushAllowed,
            showFacecam = facecamAllowed,
            brushActive = brushOpen,
            facecamActive = facecamOpen
        )
        RecordingStateHolder.updateState(
            RecordingSessionState.Recording(
                elapsedMs = elapsedMs,
                isPaused = isPaused,
                estimatedBytes = estBytes,
                isBrushOpen = brushOpen,
                isFacecamOpen = facecamOpen
            )
        )
    }

    private fun togglePauseResume() {
        val rec = mediaRecorder ?: return
        runCatching {
            if (isPaused) {
                rec.resume()
                isPaused = false
                lastTickMs = System.currentTimeMillis()
            } else {
                rec.pause()
                isPaused = true
            }
            val text = FormatUtils.formatDuration(elapsedMs)
            floatingManager?.updateStatus(text, isPaused)
            notificationManager.notify(NOTIF_ID, buildNotification(isPaused, text))
            syncRecordingState()
        }.onFailure {
            showToast(R.string.toast_pause_failed)
        }
    }

    private fun toggleBrush() {
        if (!brushAllowed) {
            brushManager?.hide()
            syncRecordingState()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            showToast(R.string.toast_overlay_required)
            return
        }
        if (brushManager?.isShowing == true) {
            brushManager?.hide()
        } else {
            brushManager = BrushOverlayManager(uiContext) { syncRecordingState() }.also { it.show() }
        }
        syncRecordingState()
    }

    private fun toggleFacecam() {
        if (!facecamAllowed) {
            facecamManager?.hide()
            syncRecordingState()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            showToast(R.string.toast_overlay_required)
            return
        }
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            showToast(R.string.toast_camera_required)
            return
        }
        if (facecamManager?.isShowing == true) {
            facecamManager?.hide()
        } else {
            facecamManager = FacecamOverlayManager(uiContext) { err ->
                showToastText(err)
            }.also { it.show(facecamShape) }
        }
        syncRecordingState()
    }

    /**
     * Captures a live PNG snapshot by briefly swapping the EXISTING single VirtualDisplay's
     * target surface (Android 14+ forbids calling createVirtualDisplay() twice per token).
     */
    private fun captureSnapshot() {
        val vd = virtualDisplay ?: return
        val recSurface = recorderSurface ?: return
        if (isCapturingSnapshot) return
        isCapturingSnapshot = true

        val snapW = captureWidth
        val snapH = captureHeight
        scope.launch(Dispatchers.IO) {
            var reader: ImageReader? = null
            var saved = false
            try {
                reader = ImageReader.newInstance(snapW, snapH, PixelFormat.RGBA_8888, 2)
                vd.setSurface(reader.surface)

                // Poll briefly until the compositor delivers a frame
                var image: android.media.Image? = null
                var attempts = 0
                while (image == null && attempts < 14) {
                    delay(50L)
                    image = runCatching { reader.acquireLatestImage() }.getOrNull()
                    attempts++
                }

                if (image != null) {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = (rowStride - pixelStride * snapW).coerceAtLeast(0)
                    val paddedWidth = snapW + (rowPadding / pixelStride)
                    val bitmap = Bitmap.createBitmap(paddedWidth, snapH, Bitmap.Config.ARGB_8888)
                    bitmap.copyPixelsFromBuffer(buffer)
                    image.close()

                    val cropped = if (paddedWidth != snapW) {
                        Bitmap.createBitmap(bitmap, 0, 0, snapW, snapH).also { bitmap.recycle() }
                    } else {
                        bitmap
                    }

                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val uri = mediaStoreRepo.createImageUri("Shot_${stamp}.png", "image/png")
                    if (uri != null) {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            cropped.compress(Bitmap.CompressFormat.PNG, 95, out)
                        }
                        mediaStoreRepo.finalizePending(uri)
                        RecordingStateHolder.notifySnapshotSaved()
                        saved = true
                    }
                    cropped.recycle()
                }
            } catch (_: Exception) {
                saved = false
            } finally {
                // Always restore the recorder surface immediately so video continues uninterrupted
                runCatching {
                    if (!isStopping) {
                        virtualDisplay?.setSurface(recSurface)
                    }
                }
                runCatching { reader?.close() }
                isCapturingSnapshot = false
            }
            showToast(if (saved) R.string.toast_snapshot_saved else R.string.toast_snapshot_failed)
        }
    }

    private fun stopRecording() {
        if (isStopping) return
        isStopping = true
        timerJob?.cancel()
        RecordingStateHolder.updateState(RecordingSessionState.Saving)

        val savedUri = outputUri
        val savedName = outputDisplayName
        val finalDuration = elapsedMs
        val wmLabel = watermarkText.ifBlank { "ClearRec" }
        val targetBitrate = videoBitrateBps
        val targetFps = activeFps
        cleanupResources(saveOutput = true)

        scope.launch {
            if (savedUri != null && watermarkEnabled && finalDuration > 0L) {
                // Stamp crisp low bottom-right ClearRec watermark onto saved video while keeping audio lossless.
                // Falls back gracefully to original MP4 if any hardware codec issue occurs.
                runCatching {
                    VideoWatermarkProcessor.burnWatermarkInPlace(
                        context = applicationContext,
                        videoUri = savedUri,
                        label = wmLabel,
                        bitrateBps = targetBitrate,
                        fps = targetFps
                    )
                }
                mediaStoreRepo.finalizePending(savedUri)
            }
            RecordingStateHolder.notifyMediaChanged()
            RecordingStateHolder.updateState(
                RecordingSessionState.Completed(savedUri, savedName, finalDuration)
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun cleanupResources(saveOutput: Boolean) {
        RecordingStateHolder.activeServiceActions = null
        floatingManager?.hide()
        floatingManager = null
        brushManager?.hide()
        brushManager = null
        facecamManager?.hide()
        facecamManager = null
        watermarkManager?.hide()
        watermarkManager = null

        unregisterReceiversAndSensors()

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        recorderSurface = null

        runCatching {
            mediaRecorder?.stop()
        }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null

        runCatching { outputPfd?.close() }
        outputPfd = null

        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null

        outputUri?.let { uri ->
            if (saveOutput) {
                mediaStoreRepo.finalizePending(uri)
            } else {
                runCatching { contentResolver.delete(uri, null, null) }
            }
        }
        outputUri = null

        releaseWakeLock()
    }

    private fun registerReceiversAndSensors() {
        if (!screenOffRegistered) {
            runCatching {
                registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
                screenOffRegistered = true
            }
        }
        syncShakeListener()
    }

    private fun syncShakeListener() {
        if (shakeEnabled && !shakeRegistered) {
            val sm = getSystemService(SensorManager::class.java)
            sensorManager = sm
            sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { accel ->
                sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
                shakeRegistered = true
            }
        } else if (!shakeEnabled && shakeRegistered) {
            sensorManager?.unregisterListener(this)
            shakeRegistered = false
        }
    }

    private fun unregisterReceiversAndSensors() {
        if (screenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffRegistered = false
        }
        sensorManager?.unregisterListener(this)
        shakeRegistered = false
        sensorManager = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !shakeEnabled) return
        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        val z = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(x * x + y * y + z * z)
        if (gForce > 2.65f) {
            val now = System.currentTimeMillis()
            if (now - lastShakeMs > 1200L) {
                lastShakeMs = now
                stopRecording()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun queryDisplayBounds(): Triple<Int, Int, Int> {
        val dpi = resources.displayMetrics.densityDpi.coerceAtLeast(160)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.maximumWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), dpi)
        } else {
            val dm = resources.displayMetrics
            Triple(dm.widthPixels, dm.heightPixels, dpi)
        }
    }

    private fun floorMultipleOf16(v: Int): Int = ((v / 16) * 16).coerceAtLeast(320)

    /**
     * Scales down (preserving aspect ratio, mod-16 aligned) until both the hardware video encoder
     * and hardware video decoder advertise support, avoiding NO_EXCEEDS_CAPABILITIES on playback.
     */
    private fun resolveSupportedVideoSize(mime: String, desiredW: Int, desiredH: Int): Pair<Int, Int> {
        val codecList = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrNull()
            ?: return Pair(floorMultipleOf16(desiredW), floorMultipleOf16(desiredH))

        fun isSoftwareCodec(name: String): Boolean =
            name.startsWith("c2.android.", ignoreCase = true) ||
                name.startsWith("OMX.google.", ignoreCase = true)

        val encoders = codecList.filter { info ->
            info.isEncoder && !isSoftwareCodec(info.name) &&
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
        val decoders = codecList.filter { info ->
            !info.isEncoder && !isSoftwareCodec(info.name) &&
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }

        fun supportedByCodecSet(infos: List<android.media.MediaCodecInfo>, w: Int, h: Int): Boolean {
            if (infos.isEmpty()) return true
            return infos.any { info ->
                runCatching {
                    info.getCapabilitiesForType(mime).videoCapabilities?.isSizeSupported(w, h) == true
                }.getOrDefault(false)
            }
        }

        val candidates = listOf(1.0f, 0.90f, 0.80f, 0.72f, 0.65f, 0.55f, 0.50f)
        for (factor in candidates) {
            val w = floorMultipleOf16((desiredW * factor).toInt())
            val h = floorMultipleOf16((desiredH * factor).toInt())
            if (supportedByCodecSet(encoders, w, h) && supportedByCodecSet(decoders, w, h)) {
                return Pair(w, h)
            }
        }
        return Pair(floorMultipleOf16(minOf(desiredW, 720)), floorMultipleOf16(minOf(desiredH, 1280)))
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClearRec::CaptureLock").apply {
            acquire(2 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isPaused: Boolean, elapsedText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingService::class.java).apply { action = ACTION_PAUSE_RESUME },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, RecordingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val shotIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, RecordingService::class.java).apply { action = ACTION_SNAPSHOT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val titleText = uiContext.getString(
            if (isPaused) R.string.notif_paused_title else R.string.notif_recording_title
        )
        val badgeText = if (isPaused) "PAUSED" else "REC"
        val badgeBg = if (isPaused) R.drawable.bg_notif_badge_paused else R.drawable.bg_notif_badge_live
        val badgeColorRes = if (isPaused) R.color.notif_badge_paused_text else R.color.notif_badge_live_text
        val badgeColor = ContextCompat.getColor(this, badgeColorRes)
        val pauseLabel = uiContext.getString(if (isPaused) R.string.studio_resume else R.string.studio_pause)
        val pauseIcon = if (isPaused) R.drawable.ic_flt_play else R.drawable.ic_flt_pause
        val shotLabel = uiContext.getString(R.string.studio_snapshot)
        val stopLabel = uiContext.getString(R.string.studio_stop)

        val compactView = RemoteViews(packageName, R.layout.notification_recording_compact).apply {
            setTextViewText(R.id.notif_title, uiContext.getString(R.string.app_name))
            setTextViewText(R.id.notif_badge, badgeText)
            setInt(R.id.notif_badge, "setBackgroundResource", badgeBg)
            setTextColor(R.id.notif_badge, badgeColor)
            setTextViewText(R.id.notif_timer, elapsedText)
            setTextViewText(R.id.notif_stop_label_compact, stopLabel)
            setOnClickPendingIntent(R.id.notif_btn_stop_compact, stopIntent)
        }

        val expandedView = RemoteViews(packageName, R.layout.notification_recording_expanded).apply {
            setTextViewText(R.id.notif_title, titleText)
            setTextViewText(R.id.notif_badge, badgeText)
            setInt(R.id.notif_badge, "setBackgroundResource", badgeBg)
            setTextColor(R.id.notif_badge, badgeColor)
            setTextViewText(R.id.notif_spec, activeSpecLine)
            setTextViewText(R.id.notif_timer, elapsedText)
            setImageViewResource(R.id.notif_pause_icon, pauseIcon)
            setTextViewText(R.id.notif_pause_label, pauseLabel)
            setTextViewText(R.id.notif_shot_label, shotLabel)
            setTextViewText(R.id.notif_stop_label, stopLabel)
            setOnClickPendingIntent(R.id.notif_btn_pause, pauseIntent)
            setOnClickPendingIntent(R.id.notif_btn_snapshot, shotIntent)
            setOnClickPendingIntent(R.id.notif_btn_stop, stopIntent)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_record)
            .setColor(ContextCompat.getColor(this, R.color.notif_badge_live_text))
            .setContentTitle(titleText)
            .setContentText(elapsedText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compactView)
            .setCustomBigContentView(expandedView)
            .setContentIntent(openIntent)
            .build()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (RecordingStateHolder.isRecordingActive && Settings.canDrawOverlays(this)) {
            mainHandler.post {
                floatingManager?.onOrientationChanged()
            }
        }
    }

    override fun onDestroy() {
        RecordingStateHolder.activeServiceActions = null
        timerJob?.cancel()
        if (!isStopping) cleanupResources(saveOutput = true)
        scope.cancel()
        super.onDestroy()
    }
}
