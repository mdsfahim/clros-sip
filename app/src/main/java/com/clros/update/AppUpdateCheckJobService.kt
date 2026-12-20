package com.clros.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.clros.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight 24-hour periodic background JobService that checks GitHub Releases for newer
 * stable builds and triggers an "Update Available" notification when one is found.
 */
class AppUpdateCheckJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        if (BuildConfig.FDROID_BUILD) {
            return false
        }
        runningJob?.cancel()
        runningJob = serviceScope.launch {
            var needsReschedule = false
            try {
                val result = AppUpdateManager.checkForUpdates(
                    context = applicationContext,
                    force = true,
                    source = UpdateCheckSource.BACKGROUND
                )
                needsReschedule = result.status is AppUpdateStatus.Error
            } catch (_: Throwable) {
                needsReschedule = true
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        runningJob = null
        return true
    }

    companion object {
        const val JOB_ID = 9401
        private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val FLEX_INTERVAL_MS = 2L * 60L * 60L * 1000L

        fun schedulePeriodicChecks(context: Context) {
            if (BuildConfig.FDROID_BUILD) return
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(JOB_ID) != null) return

            val component = ComponentName(appCtx, AppUpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(CHECK_INTERVAL_MS, FLEX_INTERVAL_MS)
                .setPersisted(true)
                .build()

            runCatching { scheduler.schedule(jobInfo) }
        }
    }
}
