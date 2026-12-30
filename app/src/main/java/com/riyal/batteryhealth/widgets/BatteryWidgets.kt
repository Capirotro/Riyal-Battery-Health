package com.riyal.batteryhealth.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.riyal.batteryhealth.MainActivity
import com.riyal.batteryhealth.R
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryRepository
import java.util.Locale
import kotlin.math.abs

object WidgetUpdater {

    private fun launchIntent(context: Context): PendingIntent {
        return PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun bgRes(glass: Boolean): Int =
        if (glass) R.drawable.widget_bg_glass else R.drawable.widget_bg_solid

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        updateBattery(context, manager, manager.getAppWidgetIds(ComponentName(context, BatteryWidget::class.java)))
        updateTemp(context, manager, manager.getAppWidgetIds(ComponentName(context, TempWidget::class.java)))
        updatePower(context, manager, manager.getAppWidgetIds(ComponentName(context, PowerWidget::class.java)))
        updateVoltage(context, manager, manager.getAppWidgetIds(ComponentName(context, VoltageWidget::class.java)))
        updateStatus(context, manager, manager.getAppWidgetIds(ComponentName(context, StatusWidget::class.java)))
        updateApps(context, manager, manager.getAppWidgetIds(ComponentName(context, AppsWidget::class.java)))
    }

    fun updateBattery(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val repo = BatteryRepository(context)
        val settings = repo.loadSettings()
        val snap = BatteryReader.readSnapshot(context, settings)
        val dumpsys = repo.loadDumpsysRaw().takeIf { it.isNotBlank() }?.let { BatteryReader.parseDumpsysBattery(it) }
        val health = BatteryReader.computeHealthEstimate(
            settings = settings,
            snapshot = snap,
            measuredFullCapMah = repo.loadMeasuredFullCapacityMah(),
            dumpsys = dumpsys,
            powerProfileMah = BatteryReader.readPowerProfileCapacityMah(context),
            appCountedCycles = repo.loadAppCountedCycles()
        )
        val tempStr = BatteryReader.formatTemperature(snap.temperatureC, settings.useFahrenheit)
        val healthText = health.healthPercent?.let { "Health %.0f%%".format(Locale.US, it) } ?: snap.healthText

        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_battery).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                setTextViewText(R.id.widget_level, "${snap.level}%")
                setTextViewText(R.id.widget_health, healthText)
                setProgressBar(R.id.widget_bar, 100, snap.level, false)
                setTextViewText(
                    R.id.widget_subtitle,
                    "${snap.statusText} • $tempStr • ${snap.pluggedText}"
                )
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    fun updateTemp(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val settings = BatteryRepository(context).loadSettings()
        val snap = BatteryReader.readSnapshot(context, settings)
        val isHot = snap.temperatureC >= settings.highTempThresholdC
        val color = if (isHot) Color.parseColor("#FB7185") else Color.parseColor("#F59E0B")
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_stat).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                setTextViewText(R.id.widget_stat_label, "TEMPERATURE")
                setTextViewText(R.id.widget_stat_value, BatteryReader.formatTemperature(snap.temperatureC, settings.useFahrenheit))
                setTextColor(R.id.widget_stat_value, color)
                setTextViewText(R.id.widget_stat_hint, snap.heatLevelText)
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    fun updatePower(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val settings = BatteryRepository(context).loadSettings()
        val snap = BatteryReader.readSnapshot(context, settings)
        val powerStr = snap.powerWatts?.let { "%.1f W".format(Locale.US, it) } ?: "—"
        val currentStr = snap.currentNowMa?.let { "%.0f mA".format(Locale.US, abs(it)) } ?: snap.statusText
        val color = if (snap.isCharging) Color.parseColor("#EA7C17") else Color.parseColor("#34D399")
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_stat).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                setTextViewText(R.id.widget_stat_label, if (snap.isCharging) "CHARGE POWER" else "DRAW POWER")
                setTextViewText(R.id.widget_stat_value, powerStr)
                setTextColor(R.id.widget_stat_value, color)
                setTextViewText(R.id.widget_stat_hint, currentStr)
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    fun updateVoltage(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val settings = BatteryRepository(context).loadSettings()
        val snap = BatteryReader.readSnapshot(context, settings)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_stat).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                setTextViewText(R.id.widget_stat_label, "VOLTAGE")
                setTextViewText(R.id.widget_stat_value, "%.2f V".format(Locale.US, snap.voltageVolts))
                setTextColor(R.id.widget_stat_value, Color.parseColor("#A78BFA"))
                setTextViewText(R.id.widget_stat_hint, "${snap.voltageMv} mV")
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    fun updateStatus(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val settings = BatteryRepository(context).loadSettings()
        val snap = BatteryReader.readSnapshot(context, settings)
        val tempStr = if (settings.useFahrenheit) {
            "%.0f°F".format(Locale.US, snap.temperatureC * 9f / 5f + 32f)
        } else {
            "%.0f°C".format(Locale.US, snap.temperatureC)
        }
        val powerStr = snap.powerWatts?.let { "%.1fW".format(Locale.US, it) } ?: "—"
        val voltStr = "%.2fV".format(Locale.US, snap.voltageVolts)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_status).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                setTextViewText(R.id.status_level, "${snap.level}%")
                setTextViewText(R.id.status_temp, tempStr)
                setTextViewText(R.id.status_power, powerStr)
                setTextViewText(R.id.status_volt, voltStr)
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }

    fun updateApps(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val settings = BatteryRepository(context).loadSettings()
        val granted = BatteryReader.hasUsageStatsPermission(context)
        val apps = if (granted) BatteryReader.readTopForegroundApps(context, 3) else emptyList()
        fun fmt(entry: com.riyal.batteryhealth.data.AppUsageEntry?): String {
            if (entry == null) return ""
            val mins = entry.durationMs / 60_000L
            val t = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
            return "${entry.label} — $t"
        }
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_apps).apply {
                setInt(R.id.widget_root, "setBackgroundResource", bgRes(settings.widgetGlassStyle))
                if (!granted) {
                    setTextViewText(R.id.apps_row_1, "Grant Usage Access in Riyal")
                    setTextViewText(R.id.apps_row_2, "Tap to open app")
                    setTextViewText(R.id.apps_row_3, "")
                } else if (apps.isEmpty()) {
                    setTextViewText(R.id.apps_row_1, "No app usage in last 24h")
                    setTextViewText(R.id.apps_row_2, "")
                    setTextViewText(R.id.apps_row_3, "")
                } else {
                    setTextViewText(R.id.apps_row_1, "1. ${fmt(apps.getOrNull(0))}")
                    setTextViewText(R.id.apps_row_2, apps.getOrNull(1)?.let { "2. ${fmt(it)}" } ?: "")
                    setTextViewText(R.id.apps_row_3, apps.getOrNull(2)?.let { "3. ${fmt(it)}" } ?: "")
                }
                setOnClickPendingIntent(R.id.widget_root, launchIntent(context))
            }
            manager.updateAppWidget(id, views)
        }
    }
}

class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateBattery(context, appWidgetManager, appWidgetIds)
    }
}

class TempWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateTemp(context, appWidgetManager, appWidgetIds)
    }
}

class PowerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updatePower(context, appWidgetManager, appWidgetIds)
    }
}

class VoltageWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateVoltage(context, appWidgetManager, appWidgetIds)
    }
}

class StatusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateStatus(context, appWidgetManager, appWidgetIds)
    }
}

class AppsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateApps(context, appWidgetManager, appWidgetIds)
    }
}
