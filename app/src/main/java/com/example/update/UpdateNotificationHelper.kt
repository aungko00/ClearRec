package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.data.FormatUtils
import com.example.util.LocaleHelper
import com.example.util.UpdateInfo

/**
 * Posts and dismisses ClearRec's custom App Update notification using the exact same
 * RemoteViews aesthetic as the Screen Recording notification bar (compact + expanded pills).
 */
object UpdateNotificationHelper {
    const val CHANNEL_ID = "clearrec_updates"
    const val NOTIFICATION_ID = 4202
    const val EXTRA_OPEN_UPDATE_DIALOG = "extra_open_update_dialog"
    const val EXTRA_VERSION_CODE = "extra_update_version_code"

    fun ensureChannel(context: Context, languageTag: String = "en") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val localized = LocaleHelper.wrapContext(context, languageTag)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            localized.getString(R.string.notif_update_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = localized.getString(R.string.notif_update_desc_fallback)
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpdateAvailable(context: Context, info: UpdateInfo, languageTag: String = "en"): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        ensureChannel(context, languageTag)
        val localized = LocaleHelper.wrapContext(context, languageTag)
        val pkg = context.packageName

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_DIALOG, true)
            putExtra(EXTRA_VERSION_CODE, info.versionCode)
        }
        val openPi = PendingIntent.getActivity(
            context,
            4210,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val laterIntent = Intent(context, UpdateActionReceiver::class.java).apply {
            action = UpdateActionReceiver.ACTION_DISMISS_UPDATE
        }
        val laterPi = PendingIntent.getBroadcast(
            context,
            4211,
            laterIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, UpdateActionReceiver::class.java).apply {
            action = UpdateActionReceiver.ACTION_SKIP_UPDATE
            putExtra(EXTRA_VERSION_CODE, info.versionCode)
        }
        val skipPi = PendingIntent.getBroadcast(
            context,
            4212,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val versionCompare = "v${BuildConfig.VERSION_NAME} → v${info.versionName}"
        val sizeSuffix = if (info.sizeBytes > 0L) " · ${FormatUtils.formatBytes(info.sizeBytes)}" else ""
        val notesText = info.releaseNotes
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(96)
            ?: localized.getString(R.string.notif_update_desc_fallback)
        val expandedSubtitle = "$notesText$sizeSuffix"

        val compact = RemoteViews(pkg, R.layout.notification_update_compact).apply {
            setTextViewText(R.id.notif_upd_title, localized.getString(R.string.notif_update_title))
            setTextViewText(R.id.notif_upd_badge, localized.getString(R.string.notif_update_badge))
            setTextViewText(R.id.notif_upd_versions, versionCompare)
            setTextViewText(R.id.notif_upd_btn_compact_label, localized.getString(R.string.notif_update_btn_short))
            setOnClickPendingIntent(R.id.notif_upd_btn_compact, openPi)
        }

        val expanded = RemoteViews(pkg, R.layout.notification_update_expanded).apply {
            setTextViewText(R.id.notif_upd_title, localized.getString(R.string.notif_update_title))
            setTextViewText(R.id.notif_upd_badge, localized.getString(R.string.notif_update_badge))
            setTextViewText(R.id.notif_upd_notes, expandedSubtitle)
            setTextViewText(R.id.notif_upd_version_right, "v${info.versionName}")
            setTextViewText(R.id.notif_upd_later_label, localized.getString(R.string.notif_update_later))
            setTextViewText(R.id.notif_upd_skip_label, localized.getString(R.string.notif_update_skip))
            setTextViewText(R.id.notif_upd_now_label, localized.getString(R.string.notif_update_now))
            setOnClickPendingIntent(R.id.notif_upd_btn_later, laterPi)
            setOnClickPendingIntent(R.id.notif_upd_btn_skip, skipPi)
            setOnClickPendingIntent(R.id.notif_upd_btn_now, openPi)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_update)
            .setContentTitle(localized.getString(R.string.notif_update_title))
            .setContentText("$versionCompare$sizeSuffix")
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openPi)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}
