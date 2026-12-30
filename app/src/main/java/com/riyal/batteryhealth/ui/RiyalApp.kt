package com.riyal.batteryhealth.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.riyal.batteryhealth.data.AppSettings
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryRepository
import com.riyal.batteryhealth.data.BatterySample
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.data.ChargerTestResult
import com.riyal.batteryhealth.data.ExportHelper
import com.riyal.batteryhealth.data.HealthHistoryEntry
import com.riyal.batteryhealth.data.ThemeMode
import com.riyal.batteryhealth.nativecore.RustCore
import com.riyal.batteryhealth.service.BatteryMonitorService
import com.riyal.batteryhealth.service.MonitorJob
import com.riyal.batteryhealth.service.PairReceiver
import com.riyal.batteryhealth.shizuku.ShizukuHelper
import com.riyal.batteryhealth.ui.components.DevOptionsRequiredDialog
import com.riyal.batteryhealth.ui.components.FloatingPillNavBar
import com.riyal.batteryhealth.ui.components.PermissionsDialog
import com.riyal.batteryhealth.ui.components.SettingsHealthDialog
import com.riyal.batteryhealth.ui.components.SunsetBackdrop
import com.riyal.batteryhealth.ui.screens.ChartsScreen
import com.riyal.batteryhealth.ui.screens.InfoScreen
import com.riyal.batteryhealth.ui.screens.OverviewScreen
import com.riyal.batteryhealth.ui.screens.SettingsScreen
import com.riyal.batteryhealth.ui.screens.UsageScreen
import com.riyal.batteryhealth.ui.theme.RiyalBatteryTheme
import com.riyal.batteryhealth.widgets.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class RiyalTab(val label: String, val icon: ImageVector) {
    HEALTH("Health", Icons.Rounded.Favorite),
    CHARGE("Charge", Icons.Rounded.Bolt),
    USAGE("Usage", Icons.Rounded.Schedule),
    INFO("Info", Icons.Rounded.Info),
    SETTINGS("Settings", Icons.Rounded.Tune)
}

@Composable
fun RiyalApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { BatteryRepository(context.applicationContext) }
    val powerManager = remember { context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager }

    val initialSettings = remember { repository.loadSettings() }
    var powerProfileMah by remember { mutableStateOf<Double?>(null) }
    var dumpsysRaw by remember { mutableStateOf(repository.loadDumpsysRaw()) }
    var currentTabOrdinal by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val currentTab = RiyalTab.entries.getOrElse(currentTabOrdinal) { RiyalTab.HEALTH }

    // First-run flow: Step 1 asks Battery Health from Settings -> Step 2 asks Permissions Setup
    var showSettingsHealthDialog by remember { mutableStateOf(!repository.isOnboardingCompleted()) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showDevOptionsDialog by remember { mutableStateOf(false) }

    var chargerTestRunning by remember { mutableStateOf(false) }
    var chargerTestRemainingSec by remember { mutableIntStateOf(0) }

    // Lightweight fast initial state — heavy probes load asynchronously on Dispatchers.IO
    var state by remember {
        mutableStateOf(
            BatteryUiState(
                settings = initialSettings,
                sessions = repository.loadSessions(),
                healthHistory = repository.loadHealthHistory(),
                unplugStats = repository.loadUnplugStats(),
                overnightSummary = repository.loadOvernightSummary(),
                lastChargerTest = repository.loadChargerTest(),
                careMetrics = repository.loadCareMetrics(),
                dischargeTest = repository.loadDischargeTest(),
                lifeTest = repository.loadLifeTest(),
                dumpsysParsed = dumpsysRaw.takeIf { it.isNotBlank() }?.let { BatteryReader.parseDumpsysBattery(it) },
                lastPairCode = repository.loadLastPairCode(),
                appCountedCycles = repository.loadAppCountedCycles(),
                lastCrashLog = repository.loadLastCrashLog(),
                developerOptionsEnabled = BatteryReader.isDeveloperOptionsEnabled(context),
                activeNetworkLabel = BatteryReader.readActiveNetworkLabel(context)
            )
        )
    }

    fun refreshPermissionsAndUsage() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val perms = BatteryReader.readPermissionChecklist(context)
                val usageGranted = BatteryReader.hasUsageStatsPermission(context)
                val topApps = if (usageGranted) BatteryReader.readTopForegroundApps(context) else emptyList()
                val netData = BatteryReader.readNetworkDataUsage24h(context)
                val devOn = BatteryReader.isDeveloperOptionsEnabled(context)
                val netLabel = BatteryReader.readActiveNetworkLabel(context)
                Triple(perms, usageGranted, topApps) to Triple(netData, devOn, netLabel)
            }
            val (a, b) = loaded
            state = state.copy(
                permissions = a.first,
                usageAccessGranted = a.second,
                topBatteryApps = a.third,
                networkDataUsage = b.first,
                developerOptionsEnabled = b.second,
                activeNetworkLabel = b.third,
                lastPairCode = repository.loadLastPairCode(),
                unplugStats = repository.loadUnplugStats(),
                overnightSummary = repository.loadOvernightSummary(),
                lastCrashLog = repository.loadLastCrashLog()
            )
        }
    }

    DisposableEffect(Unit) {
        val permListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            val msg = if (grantResult == PackageManager.PERMISSION_GRANTED) "Shizuku permission granted!" else "Shizuku permission denied"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            refreshPermissionsAndUsage()
        }
        val binderListener = Shizuku.OnBinderReceivedListener { refreshPermissionsAndUsage() }
        val deadListener = Shizuku.OnBinderDeadListener { refreshPermissionsAndUsage() }
        runCatching {
            Shizuku.addRequestPermissionResultListener(permListener)
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(deadListener)
        }
        onDispose {
            runCatching {
                Shizuku.removeRequestPermissionResultListener(permListener)
                Shizuku.removeBinderReceivedListener(binderListener)
                Shizuku.removeBinderDeadListener(deadListener)
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshPermissionsAndUsage() }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read file")
                    repository.importBackupJson(content).getOrThrow()
                }
            }
            result.onSuccess { count ->
                val freshSettings = repository.loadSettings()
                state = state.copy(
                    settings = freshSettings,
                    sessions = repository.loadSessions(),
                    healthHistory = repository.loadHealthHistory(),
                    appCountedCycles = repository.loadAppCountedCycles()
                )
                withContext(Dispatchers.IO) { runCatching { WidgetUpdater.updateAll(context) } }
                Toast.makeText(context, "Restored $count records from backup", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        } else {
            refreshPermissionsAndUsage()
        }
    }

    fun updateSettings(updated: AppSettings) {
        repository.saveSettings(updated)
        state = state.copy(settings = updated)
        scope.launch {
            val (snap, health) = withContext(Dispatchers.IO) {
                val s = BatteryReader.readSnapshot(context, updated, repository.isDetectedDualCell())
                val h = BatteryReader.computeHealthEstimate(
                    settings = updated,
                    snapshot = s,
                    measuredFullCapMah = repository.loadMeasuredFullCapacityMah(),
                    dumpsys = state.dumpsysParsed,
                    powerProfileMah = powerProfileMah,
                    appCountedCycles = repository.loadAppCountedCycles()
                )
                runCatching { WidgetUpdater.updateAll(context) }
                s to h
            }
            state = state.copy(snapshot = snap, health = health)
        }
    }

    fun toggleMonitoring(enable: Boolean) {
        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) requestNotifications()
        }
        updateSettings(state.settings.copy(monitoringEnabled = enable))
        runCatching {
            if (enable) {
                BatteryMonitorService.start(context)
                MonitorJob.schedule(context)
                Toast.makeText(context, "Monitoring & widget sync started", Toast.LENGTH_SHORT).show()
            } else {
                BatteryMonitorService.stop(context)
                Toast.makeText(context, "Monitoring stopped", Toast.LENGTH_SHORT).show()
            }
        }.onFailure { err ->
            Toast.makeText(context, "Could not toggle service: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun parseDumpsys(raw: String) {
        if (raw.isBlank()) {
            Toast.makeText(context, "Paste dumpsys battery output first", Toast.LENGTH_SHORT).show()
            return
        }
        dumpsysRaw = raw
        repository.saveDumpsysRaw(raw)
        scope.launch {
            val (parsed, updatedSettings, health) = withContext(Dispatchers.IO) {
                val p = BatteryReader.parseDumpsysBattery(raw)
                val us = if (p.savedDesignCapMah != null && !repository.isDesignCapacityInitialized()) {
                    state.settings.copy(designCapacityMah = p.savedDesignCapMah.toInt()).also { repository.saveSettings(it) }
                } else state.settings
                val h = BatteryReader.computeHealthEstimate(
                    settings = us,
                    snapshot = state.snapshot,
                    measuredFullCapMah = repository.loadMeasuredFullCapacityMah(),
                    dumpsys = p,
                    powerProfileMah = powerProfileMah,
                    appCountedCycles = repository.loadAppCountedCycles()
                )
                Triple(p, us, h)
            }
            state = state.copy(settings = updatedSettings, dumpsysParsed = parsed, health = health)
            Toast.makeText(context, "Parsed dumpsys battery data", Toast.LENGTH_SHORT).show()
        }
    }

    fun readViaShizuku() {
        scope.launch {
            val result = withContext(Dispatchers.IO) { ShizukuHelper.readDumpsysBattery() }
            result.onSuccess { parseDumpsys(it) }
                .onFailure { Toast.makeText(context, "Shizuku read failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    fun grantPermsViaShizuku() {
        scope.launch {
            val result = withContext(Dispatchers.IO) { ShizukuHelper.grantPrivilegedPermissions(context.packageName) }
            result.onSuccess {
                refreshPermissionsAndUsage()
                Toast.makeText(context, "Privileged permissions granted via Shizuku", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Grant failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Improved 15s Charger Speed Test:
     * - Samples every 500 ms (30 readings) on Dispatchers.IO
     * - Uses UNSMOOTHED rawPowerWatts (ignores lagging EMA) and drops zero glitch samples
     * - Computes median/trimmed power + peak wattage
     * - Accounts for CV taper (>=80%), thermal throttling (>=38°C), screen-on cap & 2S dual-cell mode
     */
    fun startChargerTest() {
        if (chargerTestRunning) return
        scope.launch {
            val initialSnap = withContext(Dispatchers.IO) {
                BatteryReader.readSnapshot(context, state.settings, repository.isDetectedDualCell())
            }
            if (!initialSnap.isCharging) {
                Toast.makeText(context, "Plug in a charger first to run the test", Toast.LENGTH_SHORT).show()
                return@launch
            }
            chargerTestRunning = true
            chargerTestRemainingSec = 15

            val rawWattsSamples = mutableListOf<Double>()
            val maSamples = mutableListOf<Double>()
            var peakW = 0.0
            val vStart = initialSnap.voltageMv
            var vEnd = vStart
            var vMin = vStart
            var vMax = vStart
            val tStart = initialSnap.temperatureC
            var tEnd = tStart
            var lastMult = initialSnap.powerMultiplier
            var lastLevel = initialSnap.level

            // 30 samples x 500 ms = 15s
            for (step in 0 until 30) {
                chargerTestRemainingSec = 15 - (step / 2)
                delay(500L)
                val s = withContext(Dispatchers.IO) {
                    BatteryReader.readSnapshot(context, state.settings, repository.isDetectedDualCell())
                }
                vEnd = s.voltageMv
                tEnd = s.temperatureC
                lastMult = s.powerMultiplier
                lastLevel = s.level
                if (s.voltageMv > 0) {
                    vMin = minOf(vMin, s.voltageMv)
                    vMax = maxOf(vMax, s.voltageMv)
                }
                val rawW = s.rawPowerWatts ?: s.powerWatts ?: 0.0
                val ma = abs(s.currentAvgMa ?: s.currentNowMa ?: 0.0)
                if (rawW > 0.2) {
                    rawWattsSamples += rawW
                    if (rawW > peakW) peakW = rawW
                }
                if (ma > 20.0) {
                    maSamples += ma
                }
            }

            // Use robust median of non-zero unsmoothed readings so handshake dips don't skew OG chargers low
            val sortedW = rawWattsSamples.sorted()
            val avgW = when {
                sortedW.isEmpty() -> 0.0
                sortedW.size >= 6 -> {
                    val trimmed = sortedW.drop(sortedW.size / 6).dropLast(sortedW.size / 6)
                    if (trimmed.isNotEmpty()) trimmed.average() else sortedW.average()
                }
                else -> sortedW.average()
            }
            val effectiveW = maxOf(avgW, peakW * 0.85)
            val avgMa = if (maSamples.isNotEmpty()) maSamples.average() else 0.0
            val isWarm = tEnd >= 38.0f
            val isTapering = lastLevel >= 80
            val isScreenOn = runCatching { powerManager.isInteractive }.getOrDefault(true)

            val rating = when {
                effectiveW >= 45.0 -> "Super Fast (VOOC/PD)"
                effectiveW >= 25.0 -> "Super Fast"
                effectiveW >= 14.0 -> "Fast Charger"
                effectiveW >= 7.5 -> "Standard"
                isTapering -> "Tapering ($lastLevel%)"
                isWarm -> "Thermal Limit"
                effectiveW < 2.5 -> "Trickle"
                isScreenOn -> "Screen-On Limit"
                else -> "Slow Charge"
            }

            val notes = buildList {
                if (isTapering) {
                    add("Battery is at $lastLevel% (CV taper phase): even 80W/100W OG chargers intentionally slow down above 75–80%.")
                }
                if (isWarm) {
                    add("Battery temp is %.1f °C: fast charging throttles above ~38 °C to protect cell life.".format(Locale.US, tEnd))
                }
                if (effectiveW < 14.0 && !isTapering && isScreenOn) {
                    add("Screen-on charging limits SuperVOOC/PD on many phones (OnePlus/Oppo/Realme). Re-test after locking screen briefly or waiting 10s after plug-in.")
                }
                if (lastMult < 1.5 && effectiveW in 4.0..28.0) {
                    add("Using 1S (×1 W). If you have a Dual-Cell (2S) fast-charge phone, tap '2S ×2' above.")
                }
                if (rawWattsSamples.isEmpty()) {
                    add("Android reported 0 mA during this window — try waiting 5s after plugging in or check raw values in Info tab.")
                }
            }.joinToString(" ")

            val fullMah = state.health?.estimatedFullCapacityMah ?: state.health?.designCapacityMah ?: state.settings.designCapacityMah.toDouble()
            val etaFull = BatteryReader.estimateChargeMinutes(lastLevel, 100, fullMah, avgMa)
            val result = ChargerTestResult(
                timestampMs = System.currentTimeMillis(),
                durationSeconds = 15,
                avgWatts = avgW,
                peakWatts = peakW,
                avgMa = avgMa,
                startVoltageMv = vStart,
                endVoltageMv = vEnd,
                minVoltageMv = vMin,
                maxVoltageMv = vMax,
                tempRiseC = tEnd - tStart,
                estToFullMinutes = etaFull,
                ratingLabel = rating,
                note = notes,
                dualCellMult = lastMult,
                batteryLevel = lastLevel,
                tempC = tEnd
            )
            repository.saveChargerTest(result)
            state = state.copy(lastChargerTest = result)
            chargerTestRunning = false
            chargerTestRemainingSec = 0
            Toast.makeText(context, "Test done: %.1f W ($rating)".format(Locale.US, avgW), Toast.LENGTH_LONG).show()
        }
    }

    fun exportHistoryJson() {
        scope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    File(dir, "riyal_backup_$stamp.json").apply {
                        writeText(repository.exportBackupJson(state.snapshot, state.health))
                    }
                }
                ExportHelper.shareFile(context, file, "application/json", "Export Riyal Backup (JSON)")
            }.onFailure { err ->
                Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun shareTxtReport() {
        runCatching {
            ExportHelper.exportTxtReport(context, state.snapshot, state.health, state.sessions, state.settings)
        }.onFailure {
            val text = BatteryReader.buildTextReport(state.snapshot, state.health, state.sessions, state.settings)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Riyal Battery Health Report")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Share Battery Report")) }
        }
    }

    fun shareHealthImage() {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ExportHelper.exportHealthShareImage(
                        context = context,
                        snapshot = state.snapshot,
                        health = state.health,
                        care = state.careMetrics,
                        settings = state.settings
                    )
                }
            }.onFailure { err ->
                Toast.makeText(context, "Could not render image: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun startDischargeTest() {
        val snap = state.snapshot
        if (snap == null) {
            Toast.makeText(context, "Wait for battery telemetry first", Toast.LENGTH_SHORT).show()
            return
        }
        if (snap.isCharging) {
            Toast.makeText(context, "Unplug your charger first to start the discharge test", Toast.LENGTH_LONG).show()
            return
        }
        if (snap.level < 70) {
            Toast.makeText(context, "Start at ≥70% (100% ideal) for best accuracy", Toast.LENGTH_LONG).show()
            return
        }
        val designMah = state.settings.designCapacityMah.toDouble()
        val isDualHint = snap.powerMultiplier > 1.5 || state.settings.dualCellMode == 2 || repository.isDetectedDualCell()
        val fixedCc = snap.chargeCounterMah?.let {
            BatteryReader.normalizeChargeCounterForDualCell(it, snap.level, designMah, isDualHint)
        }
        val started = com.riyal.batteryhealth.data.DischargeTestState(
            active = true,
            completed = false,
            startTimeMs = System.currentTimeMillis(),
            startLevel = snap.level,
            startChargeCounterMah = fixedCc,
            lastLevel = snap.level,
            lastChargeCounterMah = fixedCc
        )
        repository.saveDischargeTest(started)
        state = state.copy(dischargeTest = started)
        Toast.makeText(context, "Discharge Test started at ${snap.level}%", Toast.LENGTH_SHORT).show()
    }

    fun resetDischargeTest() {
        val empty = com.riyal.batteryhealth.data.DischargeTestState()
        repository.saveDischargeTest(empty)
        state = state.copy(dischargeTest = empty)
    }

    fun shareDischargeResult() {
        val dt = state.dischargeTest
        val cap = dt.resultFullCapMah?.toInt()?.toString() ?: "N/A"
        val hp = dt.resultHealthPct?.let { "%.1f%%".format(Locale.US, it) } ?: "N/A"
        val text = "Riyal Battery Health — Full Discharge Test\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "Range: ${dt.startLevel}% → ${dt.lastLevel}%\n" +
            "Discharged: ${dt.dischargedMah.toInt()} mAh\n" +
            "Estimated Full Capacity: $cap mAh\n" +
            "Estimated Health: $hp"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Discharge Capacity Test Result")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Discharge Test")) }
    }

    fun startLifeTest(brightnessPct: Int) {
        val snap = state.snapshot ?: return
        var prevBri = -1
        var prevMode = -1
        if (android.provider.Settings.System.canWrite(context)) {
            runCatching {
                prevMode = android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE)
                prevBri = android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS)
                android.provider.Settings.System.putInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                val targetVal = ((brightnessPct.coerceIn(10, 100) / 100f) * 255f).toInt().coerceIn(20, 255)
                android.provider.Settings.System.putInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, targetVal)
            }
        }
        val lt = com.riyal.batteryhealth.data.LifeTestState(
            active = true,
            startTimeMs = System.currentTimeMillis(),
            startLevel = snap.level,
            brightnessPercent = brightnessPct,
            savedPrevBrightness = prevBri,
            savedPrevAutoMode = prevMode
        )
        repository.saveLifeTest(lt)
        state = state.copy(lifeTest = lt)
        Toast.makeText(context, "Battery Life Test started ($brightnessPct%)", Toast.LENGTH_SHORT).show()
    }

    fun stopLifeTest() {
        val lt = state.lifeTest
        if (android.provider.Settings.System.canWrite(context) && (lt.savedPrevBrightness >= 0 || lt.savedPrevAutoMode >= 0)) {
            runCatching {
                if (lt.savedPrevAutoMode >= 0) {
                    android.provider.Settings.System.putInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, lt.savedPrevAutoMode)
                }
                if (lt.savedPrevBrightness >= 0) {
                    android.provider.Settings.System.putInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, lt.savedPrevBrightness)
                }
            }
        }
        val empty = com.riyal.batteryhealth.data.LifeTestState()
        repository.saveLifeTest(empty)
        state = state.copy(lifeTest = empty)
        Toast.makeText(context, "Battery Life Test stopped", Toast.LENGTH_SHORT).show()
    }

    fun deleteSession(id: Long) {
        val updated = repository.deleteSession(id)
        state = state.copy(sessions = updated)
        Toast.makeText(context, "Session deleted", Toast.LENGTH_SHORT).show()
    }

    fun launchPairingNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications()
        }
        PairReceiver.showPairingNotification(context)
        Toast.makeText(context, "Pairing notification posted — check shade", Toast.LENGTH_SHORT).show()
    }

    /** ALWAYS check Developer Options ON/OFF BEFORE showing the Wireless ADB Pair Prompt! */
    fun startWirelessPairingPrompt() {
        val devOn = BatteryReader.isDeveloperOptionsEnabled(context)
        state = state.copy(developerOptionsEnabled = devOn)
        if (!devOn) {
            showDevOptionsDialog = true
            return
        }
        launchPairingNotification()
    }

    // One-time heavy initialization off the main thread
    LaunchedEffect(Unit) {
        val initData = withContext(Dispatchers.IO) {
            runCatching { MonitorJob.schedule(context) }
            runCatching { WidgetUpdater.updateAll(context) }
            val pp = BatteryReader.readPowerProfileCapacityMah(context)
            val sysfs = BatteryReader.probeSysfs()
            val usageGranted = BatteryReader.hasUsageStatsPermission(context)
            val apps = if (usageGranted) BatteryReader.readTopForegroundApps(context) else emptyList()
            val netData = BatteryReader.readNetworkDataUsage24h(context)
            val perms = BatteryReader.readPermissionChecklist(context)
            arrayOf(pp, sysfs, usageGranted, apps, netData, perms)
        }
        @Suppress("UNCHECKED_CAST")
        val pp = initData[0] as? Double
        powerProfileMah = pp
        var s = state.settings
        if (!repository.isDesignCapacityInitialized() && pp != null) {
            s = s.copy(designCapacityMah = pp.toInt())
            repository.saveSettings(s)
        }
        @Suppress("UNCHECKED_CAST")
        state = state.copy(
            settings = s,
            estimatedPowerProfileMah = pp,
            sysfsEntries = initData[1] as List<com.riyal.batteryhealth.data.SysfsEntry>,
            usageAccessGranted = initData[2] as Boolean,
            topBatteryApps = initData[3] as List<com.riyal.batteryhealth.data.AppUsageEntry>,
            networkDataUsage = initData[4] as com.riyal.batteryhealth.data.NetworkDataUsage,
            permissions = initData[5] as com.riyal.batteryhealth.data.PermissionChecklist
        )
    }

    // Smooth background 2s telemetry polling strictly off the main thread
    LaunchedEffect(Unit) {
        while (true) {
            val currentSettings = state.settings
            val currentDumpsys = state.dumpsysParsed
            val currentPp = powerProfileMah
            val pollResult = withContext(Dispatchers.IO) {
                val snap = BatteryReader.readSnapshot(context, currentSettings, repository.isDetectedDualCell())
                val appCycles = repository.observeLevelForCycleCount(snap.level, snap.isCharging)
                val netLabel = BatteryReader.readActiveNetworkLabel(context)
                val liveUnplug = repository.advanceUnplugTracking(
                    nowMs = snap.timestampMs,
                    level = snap.level,
                    isCharging = snap.isCharging,
                    isScreenOn = runCatching { powerManager.isInteractive }.getOrDefault(true),
                    networkLabel = netLabel
                )
                val care = repository.advanceCareMetrics(
                    nowMs = snap.timestampMs,
                    level = snap.level,
                    isCharging = snap.isCharging,
                    tempC = snap.temperatureC
                )
                val designMah = currentSettings.designCapacityMah.toDouble()
                val isDualHint = snap.powerMultiplier > 1.5 || currentSettings.dualCellMode == 2 || repository.isDetectedDualCell()
                val fixedCc = snap.chargeCounterMah?.let {
                    BatteryReader.normalizeChargeCounterForDualCell(it, snap.level, designMah, isDualHint)
                }
                if (snap.isCharging && snap.level >= 100 && fixedCc != null) {
                    val prevAt100 = repository.loadAt100FullCapMah()
                    if (prevAt100 == null || fixedCc >= prevAt100 * 0.98) {
                        repository.saveAt100FullCapMah(maxOf(prevAt100 ?: 0.0, fixedCc))
                    }
                }
                val discharge = if (!snap.isCharging) {
                    repository.advanceDischargeTest(snap.level, fixedCc, designMah)
                } else {
                    repository.loadDischargeTest()
                }
                val health = BatteryReader.computeHealthEstimate(
                    settings = currentSettings,
                    snapshot = snap,
                    measuredFullCapMah = repository.loadMeasuredFullCapacityMah(),
                    dumpsys = currentDumpsys,
                    powerProfileMah = currentPp,
                    appCountedCycles = appCycles,
                    at100FullCapMah = repository.loadAt100FullCapMah(),
                    dischargeTestFullCapMah = discharge.resultFullCapMah
                )
                if (health.healthPercent != null && health.estimatedFullCapacityMah != null) {
                    repository.recordHealthSnapshot(
                        HealthHistoryEntry(
                            timestampMs = snap.timestampMs,
                            healthPercent = health.healthPercent,
                            estimatedMah = health.estimatedFullCapacityMah,
                            designMah = health.designCapacityMah,
                            cyclesApp = appCycles,
                            source = health.sourceLabel
                        )
                    )
                }
                val devOn = BatteryReader.isDeveloperOptionsEnabled(context)
                val perms = BatteryReader.readPermissionChecklist(context)
                val usageGranted = BatteryReader.hasUsageStatsPermission(context)
                val netData = if (usageGranted) BatteryReader.readNetworkDataUsage24h(context) else com.riyal.batteryhealth.data.NetworkDataUsage()
                val sessions = repository.loadSessions()
                val history = repository.loadHealthHistory()
                val overnight = repository.loadOvernightSummary()
                val pairCode = repository.loadLastPairCode()
                PollBundle(snap, health, liveUnplug, care, discharge, appCycles, netLabel, devOn, perms, usageGranted, netData, sessions, history, overnight, pairCode)
            }
            val sample = BatterySample(
                timestampMs = pollResult.snapshot.timestampMs,
                level = pollResult.snapshot.level,
                temperatureC = pollResult.snapshot.temperatureC,
                voltageMv = pollResult.snapshot.voltageMv,
                currentMa = pollResult.snapshot.currentNowMa ?: 0.0,
                powerWatts = pollResult.snapshot.powerWatts ?: 0.0,
                isCharging = pollResult.snapshot.isCharging
            )
            state = state.copy(
                snapshot = pollResult.snapshot,
                health = pollResult.health,
                samples = (state.samples + sample).takeLast(60),
                sessions = pollResult.sessions,
                healthHistory = pollResult.history,
                unplugStats = pollResult.unplugStats,
                careMetrics = pollResult.careMetrics,
                dischargeTest = pollResult.dischargeTest,
                networkDataUsage = if (pollResult.netData.hasExact24h) pollResult.netData else state.networkDataUsage,
                overnightSummary = pollResult.overnight,
                permissions = pollResult.perms,
                usageAccessGranted = pollResult.usageGranted,
                developerOptionsEnabled = pollResult.devOn,
                lastPairCode = pollResult.pairCode,
                appCountedCycles = pollResult.appCycles,
                activeNetworkLabel = pollResult.netLabel
            )
            delay(2_000L)
        }
    }

    val isLight = state.settings.themeMode == ThemeMode.LIGHT ||
        (state.settings.themeMode == ThemeMode.SYSTEM && !isSystemInDarkTheme())
    val view = LocalView.current
    SideEffect {
        runCatching {
            val window = (view.context as? android.app.Activity)?.window ?: return@runCatching
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = isLight
            controller.isAppearanceLightNavigationBars = isLight
        }
    }

    RiyalBatteryTheme(themeMode = state.settings.themeMode) {
        if (showDevOptionsDialog) {
            DevOptionsRequiredDialog(
                onRecheckAndProceed = {
                    val nowOn = BatteryReader.isDeveloperOptionsEnabled(context)
                    state = state.copy(developerOptionsEnabled = nowOn)
                    if (nowOn) {
                        showDevOptionsDialog = false
                        launchPairingNotification()
                    } else {
                        Toast.makeText(context, "Developer Options is still OFF — tap Build Number 7 times first", Toast.LENGTH_LONG).show()
                    }
                },
                onDismiss = { showDevOptionsDialog = false }
            )
        }

        if (showSettingsHealthDialog) {
            val isFirstRun = !repository.isOnboardingCompleted()
            SettingsHealthDialog(
                currentValue = state.settings.settingsHealthPercent,
                confirmLabel = if (isFirstRun) "Next: Permissions" else "Save",
                onSave = { pct ->
                    updateSettings(state.settings.copy(settingsHealthPercent = pct))
                    showSettingsHealthDialog = false
                    if (isFirstRun) showPermissionsDialog = true
                },
                onSkip = {
                    showSettingsHealthDialog = false
                    if (isFirstRun) showPermissionsDialog = true
                }
            )
        }

        if (showPermissionsDialog) {
            PermissionsDialog(
                permissions = state.permissions,
                onRequestNotifications = ::requestNotifications,
                onRequestShizuku = { ShizukuHelper.requestPermission() },
                onGrantViaShizuku = ::grantPermsViaShizuku,
                onOpenWirelessPairing = ::startWirelessPairingPrompt,
                onRefresh = ::refreshPermissionsAndUsage,
                onDismiss = {
                    repository.setOnboardingCompleted(true)
                    showPermissionsDialog = false
                }
            )
        }

        SunsetBackdrop(
            themeMode = state.settings.themeMode,
            uiStyle = state.settings.uiStyle,
            isLight = isLight
        ) {
            Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                // Smooth directional slide + subtle scale + fade tab transition
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val offsetFn: (Int) -> Int = { full -> if (forward) full / 12 else -full / 12 }
                        val exitOffsetFn: (Int) -> Int = { full -> if (forward) -full / 14 else full / 14 }
                        (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(260, easing = FastOutSlowInEasing), offsetFn) +
                            scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.98f))
                            .togetherWith(
                                fadeOut(tween(170)) +
                                    slideOutHorizontally(tween(200), exitOffsetFn)
                            )
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        RiyalTab.HEALTH -> OverviewScreen(
                            state = state,
                            onToggleMonitoring = ::toggleMonitoring,
                            onShareReport = ::shareTxtReport,
                            onShareImage = ::shareHealthImage,
                            onOpenSettingsHealthPrompt = { showSettingsHealthDialog = true },
                            onOpenDiagnostics = { currentTabOrdinal = RiyalTab.INFO.ordinal }
                        )
                        RiyalTab.CHARGE -> ChartsScreen(
                            state = state,
                            chargerTestRunning = chargerTestRunning,
                            chargerTestRemainingSec = chargerTestRemainingSec,
                            onStartChargerTest = ::startChargerTest,
                            onSetDualCellMode = { mode ->
                                RustCore.resetFilter()
                                updateSettings(state.settings.copy(dualCellMode = mode))
                            },
                            onStartDischargeTest = ::startDischargeTest,
                            onResetDischargeTest = ::resetDischargeTest,
                            onShareDischargeResult = ::shareDischargeResult,
                            onStartLifeTest = ::startLifeTest,
                            onStopLifeTest = ::stopLifeTest,
                            onDeleteSession = ::deleteSession,
                            onClearHistory = {
                                repository.clearHistory()
                                dumpsysRaw = ""
                                state = state.copy(
                                    sessions = emptyList(),
                                    healthHistory = emptyList(),
                                    dumpsysParsed = null,
                                    overnightSummary = null,
                                    lastChargerTest = null
                                )
                                Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                        RiyalTab.USAGE -> UsageScreen(
                            state = state,
                            onRefreshUsage = ::refreshPermissionsAndUsage,
                            onRefreshWidgets = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { runCatching { WidgetUpdater.updateAll(context) } }
                                    Toast.makeText(context, "All 6 widgets refreshed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        RiyalTab.INFO -> InfoScreen(
                            state = state,
                            initialDumpsysText = dumpsysRaw,
                            onRequestShizuku = { ShizukuHelper.requestPermission() },
                            onReadViaShizuku = ::readViaShizuku,
                            onGrantPermsViaShizuku = ::grantPermsViaShizuku,
                            onStartWirelessPairing = ::startWirelessPairingPrompt,
                            onOpenPermissionsDialog = { showPermissionsDialog = true },
                            onParseDumpsys = ::parseDumpsys,
                            onClearCrashLog = {
                                repository.clearLastCrashLog()
                                state = state.copy(lastCrashLog = "")
                                Toast.makeText(context, "Crash log cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                        RiyalTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onUpdateSettings = ::updateSettings,
                            onToggleMonitoring = ::toggleMonitoring,
                            onOpenPermissionsDialog = { showPermissionsDialog = true },
                            onOpenSettingsHealthPrompt = { showSettingsHealthDialog = true },
                            onExportHistoryJson = ::exportHistoryJson,
                            onImportHistoryJson = {
                                runCatching { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                            },
                            onExportTxt = ::shareTxtReport,
                            onExportCsv = { ExportHelper.exportCsvSessions(context, state.sessions) },
                            onResetAll = {
                                runCatching { BatteryMonitorService.stop(context) }
                                repository.resetAll()
                                RustCore.resetFilter()
                                dumpsysRaw = ""
                                val fresh = AppSettings(designCapacityMah = powerProfileMah?.toInt() ?: 4500)
                                repository.saveSettings(fresh)
                                state = state.copy(
                                    settings = fresh,
                                    sessions = emptyList(),
                                    samples = emptyList(),
                                    healthHistory = emptyList(),
                                    dumpsysParsed = null,
                                    overnightSummary = null,
                                    lastChargerTest = null,
                                    careMetrics = com.riyal.batteryhealth.data.CareMetrics(),
                                    dischargeTest = com.riyal.batteryhealth.data.DischargeTestState(),
                                    lifeTest = com.riyal.batteryhealth.data.LifeTestState(),
                                    appCountedCycles = 0.0,
                                    lastCrashLog = ""
                                )
                                Toast.makeText(context, "All data reset", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                FloatingPillNavBar(
                    items = RiyalTab.entries.map { it.label to it.icon },
                    selectedIndex = currentTab.ordinal,
                    themeMode = state.settings.themeMode,
                    uiStyle = state.settings.uiStyle,
                    isLight = isLight,
                    onSelect = { idx ->
                        val next = RiyalTab.entries[idx]
                        currentTabOrdinal = next.ordinal
                        if (next == RiyalTab.USAGE || next == RiyalTab.INFO) {
                            refreshPermissionsAndUsage()
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

private data class PollBundle(
    val snapshot: com.riyal.batteryhealth.data.BatterySnapshot,
    val health: com.riyal.batteryhealth.data.HealthEstimate,
    val unplugStats: com.riyal.batteryhealth.data.UnplugStats,
    val careMetrics: com.riyal.batteryhealth.data.CareMetrics,
    val dischargeTest: com.riyal.batteryhealth.data.DischargeTestState,
    val appCycles: Double,
    val netLabel: String,
    val devOn: Boolean,
    val perms: com.riyal.batteryhealth.data.PermissionChecklist,
    val usageGranted: Boolean,
    val netData: com.riyal.batteryhealth.data.NetworkDataUsage,
    val sessions: List<com.riyal.batteryhealth.data.ChargeSession>,
    val history: List<HealthHistoryEntry>,
    val overnight: com.riyal.batteryhealth.data.OvernightDrainSummary?,
    val pairCode: String
)
