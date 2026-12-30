package com.riyal.batteryhealth.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.riyal.batteryhealth.MainActivity
import com.riyal.batteryhealth.R
import com.riyal.batteryhealth.data.AppSettings
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryRepository
import com.riyal.batteryhealth.data.BatterySnapshot
import com.riyal.batteryhealth.data.ChargeSession
import com.riyal.batteryhealth.data.OvernightDrainSummary
import com.riyal.batteryhealth.data.UnplugStats
import java.util.Calendar
import java.util.Locale

class BatteryMonitorService : Service() {

    private lateinit var repository: BatteryRepository
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager
    private var workerThread: android.os.HandlerThread? = null
    private var workerHandler: Handler? = null

    private var sessionActive = false
    private var sessionStartMs = 0L
    private var sessionStartLevel = 0
    private var sessionStartMah: Double? = null
    private var sessionSource = "External"
    private var wattSum = 0.0
    private var wattSamples = 0
    private var peakWatts = 0.0
    private var peakTempC = 0f

    private var lastTickMs = 0L
    private var lastChargingState: Boolean? = null
    private var chargeAlertSent = false
    private var tempAlertSent = false
    private var lowAlertSent = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            runCatching { pollAndNotify() }
            workerHandler?.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = BatteryRepository(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        ensureChannels(this)
        workerThread = android.os.HandlerThread("riyal-monitor").also {
            it.start()
            workerHandler = Handler(it.looper)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            runCatching { finalizeSessionIfNeeded(BatteryReader.readSnapshot(this, repository.loadSettings(), repository.isDetectedDualCell())) }
            stopSelf()
            return START_NOT_STICKY
        }

        val settings = repository.loadSettings()
        val snapshot = runCatching {
            BatteryReader.readSnapshot(this, settings, repository.isDetectedDualCell())
        }.getOrNull() ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        lastTickMs = snapshot.timestampMs
        val notification = buildMonitorNotification(snapshot, settings)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID_MONITOR, notification)
            }
            true
        }.getOrDefault(false)
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        workerHandler?.removeCallbacks(tickRunnable)
        workerHandler?.postDelayed(tickRunnable, POLL_INTERVAL_MS)
        return START_STICKY
    }

    override fun onDestroy() {
        workerHandler?.removeCallbacks(tickRunnable)
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun pollAndNotify() {
        val settings = repository.loadSettings()
        val snapshot = BatteryReader.readSnapshot(this, settings, repository.isDetectedDualCell())
        val now = snapshot.timestampMs
        val deltaMs = if (lastTickMs > 0 && now > lastTickMs) (now - lastTickMs).coerceAtMost(60_000L) else 0L
        lastTickMs = now

        trackUnplugAndOvernight(snapshot, deltaMs)
        repository.observeLevelForCycleCount(snapshot.level, snapshot.isCharging)
        repository.advanceCareMetrics(now, snapshot.level, snapshot.isCharging, snapshot.temperatureC)
        val estDesign = settings.designCapacityMah.toDouble()
        val isDualHint = snapshot.powerMultiplier > 1.5 || settings.dualCellMode == 2 || repository.isDetectedDualCell()
        val fixedCc = snapshot.chargeCounterMah?.let {
            BatteryReader.normalizeChargeCounterForDualCell(it, snapshot.level, estDesign, isDualHint)
        }
        // Record true 100% full-charge counter (updates upward as trickle charge completes after hitting 100%)
        if (snapshot.isCharging && snapshot.level >= 100 && fixedCc != null) {
            val prevAt100 = repository.loadAt100FullCapMah()
            if (prevAt100 == null || fixedCc >= prevAt100 * 0.98) {
                repository.saveAt100FullCapMah(maxOf(prevAt100 ?: 0.0, fixedCc))
            }
        }
        if (!snapshot.isCharging) {
            repository.advanceDischargeTest(snapshot.level, fixedCc, estDesign)
        }
        trackSession(snapshot)
        evaluateAlerts(snapshot, settings)

        runCatching {
            notificationManager.notify(
                NOTIFICATION_ID_MONITOR,
                buildMonitorNotification(snapshot, settings)
            )
        }
        runCatching { com.riyal.batteryhealth.widgets.WidgetUpdater.updateAll(this) }
    }

    private fun trackUnplugAndOvernight(snapshot: BatterySnapshot, @Suppress("UNUSED_PARAMETER") deltaMs: Long) {
        val net = BatteryReader.readActiveNetworkLabel(this)
        repository.advanceUnplugTracking(
            nowMs = snapshot.timestampMs,
            level = snapshot.level,
            isCharging = snapshot.isCharging,
            isScreenOn = powerManager.isInteractive,
            networkLabel = net
        )
    }

    private fun trackSession(snapshot: BatterySnapshot) {
        if (snapshot.isCharging) {
            if (!sessionActive) {
                sessionActive = true
                sessionStartMs = snapshot.timestampMs
                sessionStartLevel = snapshot.level
                sessionStartMah = snapshot.chargeCounterMah
                sessionSource = snapshot.pluggedText
                wattSum = 0.0
                wattSamples = 0
                peakWatts = 0.0
                peakTempC = snapshot.temperatureC
            }
            snapshot.powerWatts?.let { w ->
                wattSum += w
                wattSamples += 1
                if (w > peakWatts) peakWatts = w
            }
            if (snapshot.temperatureC > peakTempC) {
                peakTempC = snapshot.temperatureC
            }
        } else if (sessionActive) {
            finalizeSessionIfNeeded(snapshot)
        }
    }

    private fun finalizeSessionIfNeeded(snapshot: BatterySnapshot) {
        if (!sessionActive) return
        sessionActive = false
        val levelDelta = snapshot.level - sessionStartLevel
        val durationMs = snapshot.timestampMs - sessionStartMs
        // Ignore wrong/tiny re-plug sessions started already at 100%
        if (sessionStartLevel >= 99 && levelDelta <= 1) return
        if (levelDelta >= 1 || durationMs >= 60_000L) {
            val endMah = snapshot.chargeCounterMah
            val estDesign = repository.loadSettings().designCapacityMah.toDouble()
            val isDualHint = snapshot.powerMultiplier > 1.5 || repository.isDetectedDualCell()
            val startFixed = sessionStartMah?.let {
                BatteryReader.normalizeChargeCounterForDualCell(it, sessionStartLevel.coerceAtLeast(10), estDesign, isDualHint)
            }
            val endFixed = endMah?.let {
                BatteryReader.normalizeChargeCounterForDualCell(it, snapshot.level.coerceAtLeast(10), estDesign, isDualHint)
            }
            val gainedMah = if (startFixed != null && endFixed != null && endFixed > startFixed) {
                endFixed - startFixed
            } else {
                null
            }
            if (gainedMah != null && levelDelta >= 5) {
                val estFull = gainedMah / (levelDelta / 100.0)
                if (estFull in (estDesign * 0.45)..(estDesign * 1.15)) {
                    val prev = repository.loadMeasuredFullCapacityMah()
                    val smoothed = if (prev != null) (prev * 0.65) + (estFull * 0.35) else estFull
                    repository.saveMeasuredFullCapacityMah(smoothed)
                }
            }
            val avgWatts = if (wattSamples > 0) wattSum / wattSamples else 0.0
            val durHrs = (durationMs / 3_600_000.0).coerceAtLeast(0.01)
            val integratedMah = if (snapshot.packVoltageVolts > 0.0) {
                (avgWatts / snapshot.voltageVolts.coerceAtLeast(3.0)) * 1000.0 * durHrs
            } else 0.0
            val dualCheck = com.riyal.batteryhealth.nativecore.RustCore.detectDualCell(
                levelDelta = levelDelta,
                designCapacityMah = estDesign,
                integratedCurrentMah = integratedMah,
                voltageMv = snapshot.voltageMv
            )
            if (dualCheck == 1) repository.setDetectedDualCell(true)
            else if (dualCheck == 0) repository.setDetectedDualCell(false)
            val topApps = if (BatteryReader.hasUsageStatsPermission(this)) {
                BatteryReader.readTopForegroundApps(this, 3).map { it.label }
            } else {
                emptyList()
            }
            repository.appendSession(
                ChargeSession(
                    id = snapshot.timestampMs,
                    startTimeMs = sessionStartMs,
                    endTimeMs = snapshot.timestampMs,
                    startLevel = sessionStartLevel,
                    endLevel = snapshot.level,
                    gainedMah = gainedMah,
                    avgWatts = avgWatts,
                    peakWatts = peakWatts,
                    peakTempC = peakTempC,
                    source = sessionSource,
                    topApps = topApps
                )
            )
        }
    }

    private fun evaluateAlerts(snapshot: BatterySnapshot, settings: AppSettings) {
        if (settings.chargeLimitAlertEnabled && snapshot.isCharging &&
            snapshot.level >= settings.chargeLimitPercent
        ) {
            if (!chargeAlertSent) {
                chargeAlertSent = true
                postAlert(
                    NOTIFICATION_ID_CHARGE,
                    "Charge limit reached (${snapshot.level}%)",
                    "Unplugging near ${settings.chargeLimitPercent}% helps reduce long-term battery wear."
                )
            }
        } else if (snapshot.level <= settings.chargeLimitPercent - 5 || !snapshot.isCharging) {
            chargeAlertSent = false
        }

        if (settings.highTempAlertEnabled && snapshot.temperatureC >= settings.highTempThresholdC) {
            if (!tempAlertSent) {
                tempAlertSent = true
                val formatted = BatteryReader.formatTemperature(snapshot.temperatureC, settings.useFahrenheit)
                postAlert(
                    NOTIFICATION_ID_TEMP,
                    "High battery temperature ($formatted)",
                    "Consider pausing heavy use or fast charging until the battery cools down."
                )
            }
        } else if (snapshot.temperatureC <= settings.highTempThresholdC - 3) {
            tempAlertSent = false
        }

        if (settings.lowBatteryAlertEnabled && !snapshot.isCharging &&
            snapshot.level <= settings.lowBatteryThresholdPercent
        ) {
            if (!lowAlertSent) {
                lowAlertSent = true
                postAlert(
                    NOTIFICATION_ID_LOW,
                    "Low battery (${snapshot.level}%)",
                    "Battery dropped below your ${settings.lowBatteryThresholdPercent}% care threshold."
                )
            }
        } else if (snapshot.isCharging || snapshot.level >= settings.lowBatteryThresholdPercent + 5) {
            lowAlertSent = false
        }
    }

    private fun buildMonitorNotification(
        snapshot: BatterySnapshot,
        settings: AppSettings
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BatteryMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val tempText = BatteryReader.formatTemperature(snapshot.temperatureC, settings.useFahrenheit)
        val powerText = snapshot.powerWatts?.let { "%.1f W".format(Locale.US, it) } ?: "—"
        val currentText = snapshot.currentNowMa?.let { "%.0f mA".format(Locale.US, it) } ?: "—"

        return NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("${snapshot.level}% • ${snapshot.statusText} • $tempText")
            .setContentText("Power $powerText  •  $currentText  •  ${snapshot.voltageMv} mV")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun postAlert(id: Int, title: String, body: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            id,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        notificationManager.notify(id, notification)
    }

    companion object {
        const val CHANNEL_MONITOR = "riyal_battery_monitor"
        const val CHANNEL_ALERTS = "riyal_battery_alerts"
        const val ACTION_START = "com.riyal.batteryhealth.action.START_MONITOR"
        const val ACTION_STOP = "com.riyal.batteryhealth.action.STOP_MONITOR"

        private const val NOTIFICATION_ID_MONITOR = 1001
        private const val NOTIFICATION_ID_CHARGE = 1002
        private const val NOTIFICATION_ID_TEMP = 1003
        private const val NOTIFICATION_ID_LOW = 1004
        private const val POLL_INTERVAL_MS = 5_000L

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val monitor = NotificationChannel(
                CHANNEL_MONITOR,
                context.getString(R.string.channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_monitor_desc)
                setShowBadge(false)
            }
            val alerts = NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_alerts_desc)
            }
            nm.createNotificationChannel(monitor)
            nm.createNotificationChannel(alerts)
        }

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, BatteryMonitorService::class.java).apply {
                    action = ACTION_START
                }
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, BatteryMonitorService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
        }
    }
}
