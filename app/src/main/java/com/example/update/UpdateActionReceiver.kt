package com.example.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ClearRecApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles update notification button actions (Later / Skip) and re-schedules background
 * GitHub update checks after device reboot or app upgrade.
 */
class UpdateActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DISMISS_UPDATE -> {
                UpdateNotificationHelper.cancel(context)
            }
            ACTION_SKIP_UPDATE -> {
                val versionCode = intent.getIntExtra(UpdateNotificationHelper.EXTRA_VERSION_CODE, 0)
                UpdateNotificationHelper.cancel(context)
                if (versionCode > 0) {
                    val app = context.applicationContext as? ClearRecApp ?: return
                    val pending = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            app.settingsDataStore.update {
                                it.copy(skippedUpdateVersionCode = versionCode)
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                UpdateCheckJobService.schedule(context)
                UpdateCheckJobService.triggerImmediateCheck(context)
            }
        }
    }

    companion object {
        const val ACTION_DISMISS_UPDATE = "com.example.action.DISMISS_UPDATE"
        const val ACTION_SKIP_UPDATE = "com.example.action.SKIP_UPDATE"
    }
}
