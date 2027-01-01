package com.example.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.ClearRecApp
import com.example.util.AppUpdateManager
import com.example.util.UpdateState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Periodically checks public GitHub Releases in the background (even when ClearRec is closed)
 * using Android's built-in JobScheduler (zero extra dependencies) and posts a custom
 * RemoteViews notification matching the Screen Recording notification bar style.
 */
class UpdateCheckJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                val app = applicationContext as? ClearRecApp ?: return@launch
                val state = AppUpdateManager.checkForUpdate()
                if (state is UpdateState.UpdateAvailable) {
                    val cfg = app.settingsDataStore.configFlow.first()
                    val remoteCode = state.info.versionCode
                    val shouldSkip = remoteCode > 0 && (
                        remoteCode == cfg.skippedUpdateVersionCode ||
                            remoteCode == cfg.lastNotifiedUpdateCode
                        )
                    if (!shouldSkip) {
                        val posted = UpdateNotificationHelper.showUpdateAvailable(
                            context = applicationContext,
                            info = state.info,
                            languageTag = cfg.languageTag
                        )
                        if (posted) {
                            app.settingsDataStore.update {
                                it.copy(lastNotifiedUpdateCode = remoteCode)
                            }
                        }
                    }
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    companion object {
        private const val PERIODIC_JOB_ID = 4201
        private const val ONESHOT_JOB_ID = 4203
        private const val CHECK_INTERVAL_MS = 15 * 60_000L // OS minimum periodic interval

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(PERIODIC_JOB_ID) != null) return
            val component = ComponentName(context, UpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(PERIODIC_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(CHECK_INTERVAL_MS)
                .build()
            runCatching { scheduler.schedule(jobInfo) }
        }

        fun triggerImmediateCheck(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val component = ComponentName(context, UpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(ONESHOT_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(5_000L)
                .setOverrideDeadline(60_000L)
                .build()
            runCatching { scheduler.schedule(jobInfo) }
        }
    }
}
