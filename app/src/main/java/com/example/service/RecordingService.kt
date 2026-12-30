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
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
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

        private const val CHANNEL_ID = "clearrec_recording"
        private const val NOTIF_ID = 4102
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var mediaStoreRepo: MediaStoreRepository
    private lateinit var notificationManager: NotificationManager

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputUri: Uri? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputDisplayName: String = "ClearRec.mp4"
    private var wakeLock: PowerManager.WakeLock? = null

    private var floatingManager: FloatingControlManager? = null
    private var brushManager: BrushOverlayManager? = null
    private var facecamManager: FacecamOverlayManager? = null

    private var sensorManager: SensorManager? = null
    private var shakeEnabled = false
    private var lastShakeMs = 0L
    private var stopOnScreenOff = true
    private var screenOffRegistered = false
    private var facecamShape = FacecamShape.CIRCLE

    private var timerJob: Job? = null
    private var elapsedMs = 0L
    private var lastTickMs = 0L
    private var isPaused = false
    private var videoBitrateBps = 12_000_000
    private var captureWidth = 1080
    private var captureHeight = 1920
    private var captureDpi = 420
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
                virtualDisplay?.resize(width, height, captureDpi)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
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

        val audioMode = runCatching {
            AudioSourceMode.valueOf(intent.getStringExtra(EXTRA_AUDIO_SOURCE) ?: AudioSourceMode.MIC.name)
        }.getOrDefault(AudioSourceMode.MIC)
        val wantFacecam = intent.getBooleanExtra(EXTRA_FACECAM, false)
        val wantBrush = intent.getBooleanExtra(EXTRA_BRUSH, false)
        val wantFloating = intent.getBooleanExtra(EXTRA_FLOATING, true)
        val hideFloating = intent.getBooleanExtra(EXTRA_HIDE_FLOATING, false)
        val floatingOpacity = intent.getFloatExtra(EXTRA_FLOATING_OPACITY, 0.92f)
        facecamShape = runCatching {
            FacecamShape.valueOf(intent.getStringExtra(EXTRA_FACECAM_SHAPE) ?: FacecamShape.CIRCLE.name)
        }.getOrDefault(FacecamShape.CIRCLE)
        shakeEnabled = intent.getBooleanExtra(EXTRA_SHAKE_STOP, false)
        stopOnScreenOff = intent.getBooleanExtra(EXTRA_STOP_SCREEN_OFF, true)

        val micGranted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val useMic = (audioMode == AudioSourceMode.MIC || audioMode == AudioSourceMode.INTERNAL_AND_MIC) && micGranted
        val useCam = wantFacecam && camGranted

        startCompliantForeground(useMic = useMic, useCam = useCam)

        val resolution = runCatching {
            ResolutionOption.valueOf(intent.getStringExtra(EXTRA_RESOLUTION) ?: ResolutionOption.P1080.name)
        }.getOrDefault(ResolutionOption.P1080)
        val fps = intent.getIntExtra(EXTRA_FPS, 60).coerceIn(24, 120)
        val bitrateMbps = intent.getIntExtra(EXTRA_BITRATE_MBPS, 12).coerceIn(2, 40)
        val useHevc = intent.getBooleanExtra(EXTRA_USE_HEVC, false)
        val orientation = runCatching {
            OrientationMode.valueOf(intent.getStringExtra(EXTRA_ORIENTATION) ?: OrientationMode.AUTO.name)
        }.getOrDefault(OrientationMode.AUTO)
        val audioBitrateKbps = intent.getIntExtra(EXTRA_AUDIO_BITRATE, 128)
        val prefix = intent.getStringExtra(EXTRA_PREFIX).orEmpty().ifBlank { "ClearRec" }

        videoBitrateBps = bitrateMbps * 1_000_000

        // Compute display bounds without deprecated getRealMetrics
        val (screenW, screenH, dpi) = queryDisplayBounds()
        captureDpi = dpi
        val targetLandscape = when (orientation) {
            OrientationMode.LANDSCAPE -> true
            OrientationMode.PORTRAIT -> false
            OrientationMode.AUTO -> screenW > screenH
        }
        val baseShort = minOf(screenW, screenH).coerceAtLeast(480)
        val baseLong = maxOf(screenW, screenH).coerceAtLeast(640)
        val scale = (resolution.shortSide.toFloat() / baseShort.toFloat()).coerceAtMost(1f)
        val scaledShort = makeEven((baseShort * scale).toInt())
        val scaledLong = makeEven((baseLong * scale).toInt())
        captureWidth = if (targetLandscape) scaledLong else scaledShort
        captureHeight = if (targetLandscape) scaledShort else scaledLong

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        outputDisplayName = "${prefix}_${stamp}.mp4"
        val uri = mediaStoreRepo.createVideoUri(outputDisplayName, "video/mp4")
        if (uri == null) {
            RecordingStateHolder.updateState(RecordingSessionState.Error(getString(R.string.studio_capture_error)))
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

            virtualDisplay = projection.createVirtualDisplay(
                "ClearRecDisplay",
                captureWidth,
                captureHeight,
                captureDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                mainHandler
            )

            recorder.start()
            acquireWakeLock()
            registerReceiversAndSensors()

            // Optional Overlays (only when SYSTEM_ALERT_WINDOW is granted)
            val canOverlay = Settings.canDrawOverlays(this)
            if (canOverlay && wantFloating && !hideFloating) {
                floatingManager = FloatingControlManager(
                    context = this,
                    onPauseResume = { togglePauseResume() },
                    onStop = { stopRecording() },
                    onSnapshot = { captureSnapshot() },
                    onToggleBrush = { toggleBrush() },
                    onToggleFacecam = { toggleFacecam() },
                    onDismiss = { floatingManager?.hide() }
                ).also { it.show(floatingOpacity) }
            }
            if (canOverlay && wantFacecam && camGranted) {
                facecamManager = FacecamOverlayManager(this).also { it.show(facecamShape) }
            }
            if (canOverlay && wantBrush) {
                brushManager = BrushOverlayManager(this) { syncRecordingState() }.also { it.show() }
            }

            elapsedMs = 0L
            isPaused = false
            lastTickMs = System.currentTimeMillis()
            syncRecordingState()
            startTimerLoop()
        } catch (e: Exception) {
            cleanupResources(saveOutput = false)
            RecordingStateHolder.updateState(
                RecordingSessionState.Error(e.localizedMessage ?: getString(R.string.studio_capture_error))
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

    private fun syncRecordingState() {
        val estBytes = ((elapsedMs / 1000.0) * (videoBitrateBps / 8.0)).toLong()
        RecordingStateHolder.updateState(
            RecordingSessionState.Recording(
                elapsedMs = elapsedMs,
                isPaused = isPaused,
                estimatedBytes = estBytes,
                isBrushOpen = brushManager?.isShowing == true,
                isFacecamOpen = facecamManager?.isShowing == true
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
        }
    }

    private fun toggleBrush() {
        if (!Settings.canDrawOverlays(this)) return
        if (brushManager?.isShowing == true) {
            brushManager?.hide()
        } else {
            brushManager = BrushOverlayManager(this) { syncRecordingState() }.also { it.show() }
        }
        syncRecordingState()
    }

    private fun toggleFacecam() {
        if (!Settings.canDrawOverlays(this)) return
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        if (facecamManager?.isShowing == true) {
            facecamManager?.hide()
        } else {
            facecamManager = FacecamOverlayManager(this).also { it.show(facecamShape) }
        }
        syncRecordingState()
    }

    private fun captureSnapshot() {
        val projection = mediaProjection ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
                val vd = projection.createVirtualDisplay(
                    "ClearRecSnap",
                    captureWidth,
                    captureHeight,
                    captureDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface,
                    null,
                    mainHandler
                )
                delay(220L)
                val image = reader.acquireLatestImage()
                if (image != null) {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * captureWidth
                    val bitmap = Bitmap.createBitmap(
                        captureWidth + rowPadding / pixelStride,
                        captureHeight,
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.copyPixelsFromBuffer(buffer)
                    image.close()

                    val cropped = Bitmap.createBitmap(bitmap, 0, 0, captureWidth, captureHeight)
                    if (cropped !== bitmap) bitmap.recycle()

                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val uri = mediaStoreRepo.createImageUri("Shot_${stamp}.png", "image/png")
                    if (uri != null) {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            cropped.compress(Bitmap.CompressFormat.PNG, 95, out)
                        }
                        mediaStoreRepo.finalizePending(uri)
                        RecordingStateHolder.notifySnapshotSaved()
                    }
                    cropped.recycle()
                }
                vd?.release()
                reader.close()
            }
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
        cleanupResources(saveOutput = true)

        RecordingStateHolder.notifyMediaChanged()
        RecordingStateHolder.updateState(
            RecordingSessionState.Completed(savedUri, savedName, finalDuration)
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupResources(saveOutput: Boolean) {
        floatingManager?.hide()
        floatingManager = null
        brushManager?.hide()
        brushManager = null
        facecamManager?.hide()
        facecamManager = null

        unregisterReceiversAndSensors()

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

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
        if (shakeEnabled) {
            val sm = getSystemService(SensorManager::class.java)
            sensorManager = sm
            sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { accel ->
                sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    private fun unregisterReceiversAndSensors() {
        if (screenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffRegistered = false
        }
        sensorManager?.unregisterListener(this)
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

    private fun makeEven(v: Int): Int = if (v % 2 == 0) v else v - 1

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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_record)
            .setContentTitle(
                getString(if (isPaused) R.string.notif_paused_title else R.string.notif_recording_title)
            )
            .setContentText(elapsedText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                0,
                getString(if (isPaused) R.string.studio_resume else R.string.studio_pause),
                pauseIntent
            )
            .addAction(0, getString(R.string.studio_snapshot), shotIntent)
            .addAction(0, getString(R.string.studio_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        if (!isStopping) cleanupResources(saveOutput = true)
        scope.cancel()
        super.onDestroy()
    }
}
