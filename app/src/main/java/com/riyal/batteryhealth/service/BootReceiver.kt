package com.riyal.batteryhealth.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riyal.batteryhealth.data.BatteryRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { MonitorJob.schedule(context) }
            runCatching { com.riyal.batteryhealth.widgets.WidgetUpdater.updateAll(context) }
            val settings = BatteryRepository(context).loadSettings()
            if (settings.monitoringEnabled && settings.startOnBoot) {
                runCatching { BatteryMonitorService.start(context) }
            }
        }
    }
}
