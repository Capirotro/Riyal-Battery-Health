package com.riyal.batteryhealth.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.riyal.batteryhealth.widgets.WidgetUpdater

class MonitorJob : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        Thread {
            try {
                val repo = com.riyal.batteryhealth.data.BatteryRepository(this)
                val snap = com.riyal.batteryhealth.data.BatteryReader.readSnapshot(
                    this,
                    repo.loadSettings(),
                    repo.isDetectedDualCell()
                )
                val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                val net = com.riyal.batteryhealth.data.BatteryReader.readActiveNetworkLabel(this)
                repo.observeLevelForCycleCount(snap.level, snap.isCharging)
                repo.advanceUnplugTracking(snap.timestampMs, snap.level, snap.isCharging, pm.isInteractive, net)
                WidgetUpdater.updateAll(this)
            } catch (_: Throwable) {
            } finally {
                runCatching { jobFinished(params, false) }
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    companion object {
        private const val JOB_ID = 2001
        private const val INTERVAL_MS = 15L * 60L * 1000L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            val info = JobInfo.Builder(
                JOB_ID,
                ComponentName(context, MonitorJob::class.java)
            )
                .setPeriodic(INTERVAL_MS)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
        }

        fun cancel(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            scheduler.cancel(JOB_ID)
        }
    }
}
