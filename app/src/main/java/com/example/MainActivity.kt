package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.example.data.AudioSourceMode
import com.example.ui.ClearRecRoot
import com.example.update.UpdateNotificationHelper
import com.example.viewmodel.ClearRecViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ClearRecViewModel by viewModels()

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startWithCountdown(result.resultCode, result.data!!)
        }
    }

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Proceed to capture consent if user initiated recording
        if (pendingCaptureAfterPermission) {
            pendingCaptureAfterPermission = false
            launchSystemCaptureConsent()
        }
    }

    private val singlePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private var pendingCaptureAfterPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedTheme = (application as ClearRecApp).initialConfig.themeMode
        window.setBackgroundDrawable(ColorDrawable(savedTheme.backgroundArgb))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !savedTheme.isDarkTheme
            isAppearanceLightNavigationBars = !savedTheme.isDarkTheme
        }

        setContent {
            ClearRecRoot(
                viewModel = viewModel,
                onRequestScreenCapture = { prepareAndStartCapture() },
                onRequestMicPermission = {
                    singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onRequestCamPermission = {
                    singlePermissionLauncher.launch(Manifest.permission.CAMERA)
                },
                onRequestNotifPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("auto_trigger_record", false)) {
            intent.removeExtra("auto_trigger_record")
            prepareAndStartCapture()
        }
        if (intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_UPDATE_DIALOG, false)) {
            intent.removeExtra(UpdateNotificationHelper.EXTRA_OPEN_UPDATE_DIALOG)
            UpdateNotificationHelper.cancel(this)
            viewModel.openUpdateFromNotification()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshMedia()
        viewModel.checkForUpdates(silent = true)
    }

    private fun prepareAndStartCapture() {
        val cfg = viewModel.config.value
        val needed = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }

        val wantsMic = cfg.audioSource == AudioSourceMode.MIC || cfg.audioSource == AudioSourceMode.INTERNAL_AND_MIC
        if (wantsMic &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.RECORD_AUDIO
        }

        if (cfg.facecamEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.CAMERA
        }

        if (needed.isNotEmpty()) {
            pendingCaptureAfterPermission = true
            runtimePermissionLauncher.launch(needed.toTypedArray())
        } else {
            launchSystemCaptureConsent()
        }
    }

    private fun launchSystemCaptureConsent() {
        val mpManager = getSystemService(MediaProjectionManager::class.java)
        val captureIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mpManager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice())
        } else {
            mpManager.createScreenCaptureIntent()
        }
        screenCaptureLauncher.launch(captureIntent)
    }
}
