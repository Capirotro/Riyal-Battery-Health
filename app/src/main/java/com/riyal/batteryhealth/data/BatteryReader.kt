package com.riyal.batteryhealth.data

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import java.io.File
import java.util.Locale
import kotlin.math.abs

object BatteryReader {

    private const val EXTRA_CYCLE_COUNT_COMPAT = "android.os.extra.CYCLE_COUNT"
    private const val EXTRA_CHARGING_STATUS_COMPAT = "android.os.extra.CHARGING_STATUS"

    private val SYSFS_CANDIDATES = listOf(
        "/sys/class/power_supply/battery/capacity",
        "/sys/class/power_supply/battery/health",
        "/sys/class/power_supply/battery/status",
        "/sys/class/power_supply/battery/temp",
        "/sys/class/power_supply/battery/voltage_now",
        "/sys/class/power_supply/battery/batt_vol",
        "/sys/class/power_supply/battery/current_now",
        "/sys/class/power_supply/battery/charge_full",
        "/sys/class/power_supply/battery/charge_full_design",
        "/sys/class/power_supply/battery/cycle_count",
        "/sys/class/power_supply/battery/battery_cycle",
        "/sys/class/power_supply/battery/battery_cycle_count",
        "/sys/class/power_supply/battery/batt_soh",
        "/sys/class/power_supply/battery/technology",
        "/sys/class/power_supply/main/charge_full",
        "/sys/class/power_supply/main/charge_full_design",
        "/sys/class/power_supply/qcom-battery/charge_full",
        "/sys/class/power_supply/qcom-battery/charge_full_design",
        "/sys/class/power_supply/bms/voltage_now",
        "/sys/class/power_supply/bms/charge_full",
        "/sys/class/power_supply/bms/charge_full_design",
        "/sys/class/power_supply/bms/cycle_count",
        "/sys/class/power_supply/maxfg/charge_full",
        "/sys/class/power_supply/maxfg/charge_full_design",
        "/sys/class/power_supply/maxfg/cycle_count"
    )

    fun readSnapshot(
        context: Context,
        settings: AppSettings,
        detectedDualCellOverride: Boolean? = null
    ): BatterySnapshot {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val bmCapacity = runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrDefault(-1)
        val level = when {
            rawLevel >= 0 -> ((rawLevel * 100f) / rawScale).toInt().coerceIn(0, 100)
            bmCapacity in 0..100 -> bmCapacity
            else -> 0
        }

        val statusCode = intent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN
        ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val healthCode = intent?.getIntExtra(
            BatteryManager.EXTRA_HEALTH,
            BatteryManager.BATTERY_HEALTH_UNKNOWN
        ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val pluggedCode = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = statusCode == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusCode == BatteryManager.BATTERY_STATUS_FULL && pluggedCode != 0
        val isPresent = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.takeIf { it.isNotBlank() } ?: "Unknown"
        var voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        if (voltageMv <= 0) {
            voltageMv = readFirstSysfsLong(
                listOf(
                    "/sys/class/power_supply/battery/voltage_now",
                    "/sys/class/power_supply/battery/batt_vol",
                    "/sys/class/power_supply/bms/voltage_now"
                )
            )?.let { raw ->
                when {
                    raw > 20_000L -> (raw / 1000L).toInt()
                    raw in 1L..25L -> (raw * 1000L).toInt()
                    else -> raw.toInt()
                }
            } ?: 0
        }
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempTenths / 10f

        var rawCurrentNow = runCatching { bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }
            .getOrNull()
            ?.takeIf { it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }
        val rawCurrentAvg = runCatching { bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE) }
            .getOrNull()
            ?.takeIf { it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }

        // Fallback to sysfs current_now if BatteryManager is missing or transiently returns 0 while charging
        if (rawCurrentNow == null || (rawCurrentNow == 0L && isCharging)) {
            val sysfsCur = readFirstSysfsLong(
                listOf(
                    "/sys/class/power_supply/battery/current_now",
                    "/sys/class/power_supply/bms/current_now",
                    "/sys/class/power_supply/main/current_now"
                )
            )
            if (sysfsCur != null && sysfsCur != 0L) {
                rawCurrentNow = sysfsCur
            }
        }

        val detectedDual = detectedDualCellOverride ?: BatteryRepository(context).isDetectedDualCell()
        val powerRes = com.riyal.batteryhealth.nativecore.RustCore.computePower(
            rawCurrentNow = rawCurrentNow,
            rawCurrentAvg = rawCurrentAvg,
            voltageMv = voltageMv,
            isCharging = isCharging,
            invertSign = settings.invertCurrentSign,
            dualCellMode = settings.dualCellMode,
            detectedDualCell = detectedDual
        )
        val hasAnyCurrent = (rawCurrentNow != null && rawCurrentNow != 0L) || (rawCurrentAvg != null && rawCurrentAvg != 0L)
        val currentNowMa: Double? = if (hasAnyCurrent) powerRes.currentNowMa else null
        val currentAvgMa: Double? = if (hasAnyCurrent) powerRes.currentAvgMa else null
        val signedCurrentMa: Double? = if (hasAnyCurrent) powerRes.signedCurrentMa else null
        val powerWatts: Double? = if (currentNowMa != null && voltageMv > 0) powerRes.powerWatts else null
        val rawPowerWatts: Double? = if (currentNowMa != null && voltageMv > 0) powerRes.rawPowerWatts else null
        val unitLabel = if (powerRes.unitIsMa) "mA" else "µA"

        val rawChargeCounter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it > 0 && it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }
        val chargeCounterMah = rawChargeCounter?.let { it / 1000.0 }

        val energyCounterNwh = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
            .takeIf { it > 0 && it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }

        val cycleCount = if (intent != null && intent.hasExtra(EXTRA_CYCLE_COUNT_COMPAT)) {
            intent.getIntExtra(EXTRA_CYCLE_COUNT_COMPAT, -1).takeIf { it >= 0 }
        } else {
            null
        }

        val chargingStatusCode = if (Build.VERSION.SDK_INT >= 34 && intent != null &&
            intent.hasExtra(EXTRA_CHARGING_STATUS_COMPAT)
        ) {
            intent.getIntExtra(EXTRA_CHARGING_STATUS_COMPAT, -1)
        } else {
            -1
        }
        val chargingStatusText = chargingStatusCode.takeIf { it >= 0 }?.let { chargingPolicyLabel(it) }

        val cpuTempC = readCpuTempC()
        val (heatLevelText, thermalRoomPct) = readThermalInfo(context)
        val batteryTypeHint = when {
            voltageMv in 6500..9500 -> "Dual-Cell (2S pack V)"
            powerRes.dualCellMultiplier > 1.5 -> "Dual-Cell (2S • ×2 W)"
            detectedDual && settings.dualCellMode == 0 -> "Dual-Cell (Detected)"
            voltageMv in 3000..4700 -> "Single-Cell ($technology)"
            else -> "Not Checked Yet"
        }

        val rawFields = buildList {
            add("Native Engine" to com.riyal.batteryhealth.nativecore.RustCore.version())
            add("Android API" to "SDK ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            add("Device" to "${Build.MANUFACTURER} ${Build.MODEL}")
            add("Build" to Build.DISPLAY)
            add("Cell Mode" to "$batteryTypeHint (×${powerRes.dualCellMultiplier.toInt()})")
            add("Current Unit" to unitLabel)
            add("EXTRA_LEVEL / SCALE" to "$rawLevel / $rawScale ($level%)")
            add("EXTRA_STATUS" to "${statusLabel(statusCode)} ($statusCode)")
            add("EXTRA_HEALTH" to "${healthLabel(healthCode)} ($healthCode)")
            add("EXTRA_PLUGGED" to "${pluggedLabel(pluggedCode)} ($pluggedCode)")
            add("EXTRA_PRESENT" to isPresent.toString())
            add("EXTRA_TECHNOLOGY" to technology)
            add("EXTRA_VOLTAGE" to "$voltageMv mV (pack %.3f V)".format(Locale.US, powerRes.packVoltageVolts))
            add("EXTRA_TEMPERATURE" to "$tempTenths (%.1f °C)".format(Locale.US, temperatureC))
            add("CPU Temp" to (cpuTempC?.let { "%.1f °C".format(Locale.US, it) } ?: "Not readable"))
            add("Heat Level" to heatLevelText)
            add("Before Slowdown" to (thermalRoomPct?.let { "$it%" } ?: "Unavailable"))
            add("PROPERTY_CAPACITY" to if (bmCapacity in 0..100) "$bmCapacity%" else "N/A")
            add("PROPERTY_CURRENT_NOW" to (rawCurrentNow?.toString() ?: "Unavailable"))
            add("PROPERTY_CURRENT_AVG" to (rawCurrentAvg?.toString() ?: "Unavailable"))
            add(
                "PROPERTY_CHARGE_COUNTER" to if (rawChargeCounter != null) {
                    "$rawChargeCounter µAh (%.0f mAh)".format(Locale.US, chargeCounterMah ?: 0.0)
                } else {
                    "Unavailable"
                }
            )
            add("PROPERTY_ENERGY_COUNTER" to (energyCounterNwh?.let { "$it nWh" } ?: "Unavailable"))
            add("EXTRA_CYCLE_COUNT" to (cycleCount?.toString() ?: "Not exposed by OS"))
            if (chargingStatusText != null) {
                add("EXTRA_CHARGING_STATUS" to "$chargingStatusText ($chargingStatusCode)")
            }
        }

        return BatterySnapshot(
            timestampMs = System.currentTimeMillis(),
            level = level,
            scale = rawScale,
            statusCode = statusCode,
            statusText = statusLabel(statusCode),
            healthCode = healthCode,
            healthText = healthLabel(healthCode),
            pluggedCode = pluggedCode,
            pluggedText = pluggedLabel(pluggedCode),
            isCharging = isCharging,
            isPresent = isPresent,
            technology = technology,
            voltageMv = voltageMv,
            temperatureC = temperatureC,
            cpuTempC = cpuTempC,
            heatLevelText = heatLevelText,
            thermalRoomPercent = thermalRoomPct,
            rawCurrentNow = rawCurrentNow,
            rawCurrentAvg = rawCurrentAvg,
            currentNowMa = currentNowMa,
            currentAvgMa = currentAvgMa,
            signedCurrentMa = signedCurrentMa,
            powerWatts = powerWatts,
            rawPowerWatts = rawPowerWatts,
            packVoltageVolts = powerRes.packVoltageVolts,
            currentUnitLabel = unitLabel,
            powerMultiplier = powerRes.dualCellMultiplier,
            chargeCounterMah = chargeCounterMah,
            energyCounterNwh = energyCounterNwh,
            cycleCount = cycleCount,
            chargingStatusText = chargingStatusText,
            batteryTypeHint = batteryTypeHint,
            rawFields = rawFields
        )
    }

    /** Safely probes readable thermal zones for CPU/SoC temperature without root. */
    fun readCpuTempC(): Float? {
        return runCatching {
            val base = File("/sys/class/thermal")
            if (!base.exists() || !base.canRead()) return null
            val zones = base.listFiles()?.filter { it.name.startsWith("thermal_zone") }.orEmpty()
            var fallback: Float? = null
            for (zone in zones) {
                val type = runCatching { File(zone, "type").readText().trim().lowercase(Locale.US) }.getOrNull() ?: continue
                val raw = runCatching { File(zone, "temp").readText().trim().toFloatOrNull() }.getOrNull() ?: continue
                val tempC = if (raw > 1000f) raw / 1000f else if (raw > 150f) raw / 10f else raw
                if (tempC !in 10f..115f) continue
                if (type.contains("cpu") || type.contains("soc") || type.contains("ap") ||
                    type.contains("tsens") || type.contains("kryo") || type.contains("big") ||
                    type.contains("little") || type.contains("cluster") || type.contains("gpu")
                ) {
                    return tempC
                }
                if (fallback == null) fallback = tempC
            }
            fallback
        }.getOrNull()
    }

    fun wearGrade(healthPct: Double?): String = when {
        healthPct == null -> "Measuring"
        healthPct >= 92.0 -> "Excellent"
        healthPct >= 85.0 -> "Good"
        healthPct >= 75.0 -> "Fair"
        else -> "Replace Soon"
    }

    fun estimateChargeMinutes(
        currentLevel: Int,
        targetLevel: Int,
        fullCapMah: Double,
        chargeCurrentMa: Double?
    ): Int? {
        val ma = chargeCurrentMa ?: return null
        return com.riyal.batteryhealth.nativecore.RustCore.estimateChargeMinutes(
            currentLevel = currentLevel,
            targetLevel = targetLevel,
            fullCapMah = fullCapMah,
            chargeCurrentMa = ma
        )
    }

    fun readThermalInfo(context: Context): Pair<String, Int?> {
        val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val heatText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (pm.currentThermalStatus) {
                android.os.PowerManager.THERMAL_STATUS_NONE -> "Normal"
                android.os.PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
                android.os.PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                android.os.PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
                android.os.PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                android.os.PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                android.os.PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Normal"
            }
        } else {
            "Normal"
        }
        val roomPct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                com.riyal.batteryhealth.nativecore.RustCore.thermalRoomPercent(pm.getThermalHeadroom(0))
            }.getOrNull()
        } else {
            null
        }
        return heatText to roomPct
    }

    fun readActiveNetworkLabel(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val network = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
            when {
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Offline"
            }
        }.getOrDefault("Offline")
    }

    /** Returns true when Developer Options is toggled ON in Android Settings. */
    fun isDeveloperOptionsEnabled(context: Context): Boolean {
        return runCatching {
            android.provider.Settings.Global.getInt(
                context.contentResolver,
                android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)
    }

    /** Reads cumulative device RX+TX traffic bytes since boot (zero permissions required). */
    fun readCurrentTrafficBytes(): Pair<Long, Long> {
        val total = runCatching {
            val rx = android.net.TrafficStats.getTotalRxBytes()
            val tx = android.net.TrafficStats.getTotalTxBytes()
            if (rx >= 0L && tx >= 0L) rx + tx else -1L
        }.getOrDefault(-1L)
        val mobile = runCatching {
            val rx = android.net.TrafficStats.getMobileRxBytes()
            val tx = android.net.TrafficStats.getMobileTxBytes()
            if (rx >= 0L && tx >= 0L) rx + tx else -1L
        }.getOrDefault(-1L)
        return total to mobile
    }

    /**
     * Reads exact last-24h Wi-Fi and Mobile bytes via NetworkStatsManager (requires Usage Access, NO INTERNET permission).
     */
    @Suppress("DEPRECATION")
    fun readNetworkDataUsage24h(context: Context): NetworkDataUsage {
        if (!hasUsageStatsPermission(context)) return NetworkDataUsage()
        return runCatching {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as android.app.usage.NetworkStatsManager
            val end = System.currentTimeMillis()
            val start = end - 24L * 60L * 60L * 1000L

            val wifiBucket = runCatching {
                nsm.querySummaryForDevice(android.net.ConnectivityManager.TYPE_WIFI, "", start, end)
            }.getOrNull()
            val mobileBucket = runCatching {
                nsm.querySummaryForDevice(android.net.ConnectivityManager.TYPE_MOBILE, null, start, end)
            }.getOrNull()

            val wifiBytes = wifiBucket?.let { (it.rxBytes + it.txBytes).coerceAtLeast(0L) } ?: 0L
            val mobileBytes = mobileBucket?.let { (it.rxBytes + it.txBytes).coerceAtLeast(0L) } ?: 0L
            NetworkDataUsage(
                wifiBytes24h = wifiBytes,
                mobileBytes24h = mobileBytes,
                hasExact24h = wifiBucket != null || mobileBucket != null
            )
        }.getOrDefault(NetworkDataUsage())
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1024.0 * 1024.0 * 1024.0 -> "%.2f GB".format(Locale.US, b / (1024.0 * 1024.0 * 1024.0))
            b >= 1024.0 * 1024.0 -> "%.1f MB".format(Locale.US, b / (1024.0 * 1024.0))
            b >= 1024.0 -> "%.0f KB".format(Locale.US, b / 1024.0)
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }

    private fun readFirstSysfsLong(paths: List<String>): Long? {
        for (path in paths) {
            val value = runCatching {
                val f = File(path)
                if (f.exists() && f.canRead()) {
                    f.readText().trim().toLongOrNull()
                } else null
            }.getOrNull()
            if (value != null) return value
        }
        return null
    }

    /** Normalizes OEM current readings (µA vs mA) to milliamperes. */
    fun normalizeCurrentMa(raw: Long, invert: Boolean): Double {
        val scaled = if (abs(raw) >= 10_000L) raw / 1000.0 else raw.toDouble()
        return if (invert) -scaled else scaled
    }

    @SuppressLint("PrivateApi")
    fun readPowerProfileCapacityMah(context: Context): Double? {
        return runCatching {
            val clazz = Class.forName("com.android.internal.os.PowerProfile")
            val instance = clazz.getConstructor(Context::class.java).newInstance(context)
            val method = clazz.getMethod("getBatteryCapacity")
            val value = (method.invoke(instance) as? Number)?.toDouble()
            value?.takeIf { it in 500.0..25_000.0 }
        }.getOrNull()
    }

    fun probeSysfs(): List<SysfsEntry> {
        return SYSFS_CANDIDATES.mapNotNull { path ->
            runCatching {
                val file = File(path)
                if (file.exists() && file.canRead()) {
                    val value = file.readText().trim().take(80)
                    if (value.isNotEmpty()) SysfsEntry(path, value) else null
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    fun parseDumpsysBattery(rawText: String): DumpsysParsed {
        val notes = mutableListOf<String>()
        var level: Int? = null
        var voltageMv: Int? = null
        var tempC: Float? = null
        var chargeCounterMah: Double? = null
        var cycleCount: Int? = null
        var healthCode: Int? = null
        var savedAsoc: Int? = null
        var savedFullCap: Double? = null
        var savedDesignCap: Double? = null
        var firstUseDate: String? = null
        var manufactureDate: String? = null

        val kvRegex = Regex("""^\s*([A-Za-z0-9_.\s]+?)\s*[:=]\s*(.+?)\s*$""")
        for (line in rawText.lineSequence()) {
            val m = kvRegex.matchEntire(line) ?: continue
            val key = m.groupValues[1].trim().lowercase(Locale.US)
            val value = m.groupValues[2].trim()
            val numLong = value.replace(Regex("[^0-9.-]"), "").toDoubleOrNull()

            when {
                key == "level" && numLong != null -> level = numLong.toInt()
                key == "voltage" && numLong != null -> voltageMv = numLong.toInt()
                key == "temperature" && numLong != null -> tempC = (numLong / 10.0).toFloat()
                key == "charge counter" && numLong != null -> {
                    chargeCounterMah = if (numLong > 20_000) numLong / 1000.0 else numLong
                }
                key == "health" && numLong != null -> healthCode = numLong.toInt()
                (key.contains("cycle") || key == "msavedbatteryusage") && numLong != null -> {
                    val candidate = if (key == "msavedbatteryusage" && numLong > 10000) {
                        (numLong / 100.0).toInt()
                    } else {
                        numLong.toInt()
                    }
                    if (cycleCount == null && candidate in 0..10_000) {
                        cycleCount = candidate
                        if (key == "msavedbatteryusage") {
                            notes += "Parsed Samsung mSavedBatteryUsage (${numLong.toInt()}) ≈ $candidate cycles"
                        }
                    }
                }
                key == "msavedbatteryasoc" && numLong != null && numLong in 1.0..120.0 -> {
                    savedAsoc = numLong.toInt()
                    notes += "Found OEM ASOC (state of health): $savedAsoc%"
                }
                (key.contains("charge_full_design") || key == "design capacity") && numLong != null -> {
                    savedDesignCap = if (numLong > 25_000) numLong / 1000.0 else numLong
                }
                (key.contains("charge_full") || key.contains("full capacity")) && numLong != null -> {
                    savedFullCap = if (numLong > 25_000) numLong / 1000.0 else numLong
                }
                key.contains("first") && key.contains("use") && value.isNotBlank() -> firstUseDate = value
                key.contains("manufactur") && value.isNotBlank() -> manufactureDate = value
            }
        }

        if (level == null && cycleCount == null && savedAsoc == null && chargeCounterMah == null) {
            notes += "No standard dumpsys battery fields recognized. Paste the full output of: adb shell dumpsys battery"
        }

        return DumpsysParsed(
            rawLength = rawText.length,
            level = level,
            voltageMv = voltageMv,
            temperatureC = tempC,
            chargeCounterMah = chargeCounterMah,
            cycleCount = cycleCount,
            healthCode = healthCode,
            savedAsocPercent = savedAsoc,
            savedFullCapMah = savedFullCap,
            savedDesignCapMah = savedDesignCap,
            firstUseDate = firstUseDate,
            manufactureDate = manufactureDate,
            notes = notes
        )
    }

    /**
     * Normalizes dual-cell (2S) charge counters that report a single cell's capacity (~50% of rated pack).
     * Fixes phones (e.g., OnePlus, iQOO, vivo) that otherwise show ~45–50% health.
     */
    fun normalizeChargeCounterForDualCell(
        rawMah: Double,
        level: Int,
        designMah: Double,
        isDualCellHint: Boolean
    ): Double {
        if (rawMah <= 0.0 || level < 10 || designMah < 1000.0) return rawMah
        val projected = rawMah / (level / 100.0)
        val ratio = projected / designMah
        return if (ratio in 0.36..0.58 && (isDualCellHint || designMah >= 3800.0)) {
            rawMah * 2.0
        } else {
            rawMah
        }
    }

    fun computeHealthEstimate(
        settings: AppSettings,
        snapshot: BatterySnapshot?,
        measuredFullCapMah: Double?,
        dumpsys: DumpsysParsed?,
        powerProfileMah: Double?,
        appCountedCycles: Double = 0.0,
        at100FullCapMah: Double? = null,
        dischargeTestFullCapMah: Double? = null
    ): HealthEstimate {
        val designMah = when {
            settings.designCapacityMah in 500..25_000 -> settings.designCapacityMah.toDouble()
            dumpsys?.savedDesignCapMah != null -> dumpsys.savedDesignCapMah
            powerProfileMah != null -> powerProfileMah
            else -> 4500.0
        }

        val isDualHint = (snapshot?.powerMultiplier ?: 1.0) > 1.5 ||
            settings.dualCellMode == 2 ||
            com.riyal.batteryhealth.nativecore.RustCore.knownDualCellHint

        // Gather all valid capacity methods with weights (higher weight = more reliable)
        val weighted = mutableListOf<Triple<String, Double, Double>>() // (label, fullCapMah, weight)

        if (settings.manualFullCapacityMah in 500..25_000) {
            weighted += Triple("Manual", settings.manualFullCapacityMah.toDouble(), 5.0)
        }
        dumpsys?.savedFullCapMah?.takeIf { it in (designMah * 0.45)..(designMah * 1.15) }?.let {
            weighted += Triple("dumpsys full", it, 4.0)
        }
        dumpsys?.savedAsocPercent?.takeIf { it in 40..105 }?.let {
            weighted += Triple("OEM ASOC", designMah * (it / 100.0), 4.0)
        }
        dischargeTestFullCapMah?.takeIf { it in (designMah * 0.45)..(designMah * 1.15) }?.let {
            weighted += Triple("Discharge Test", it, 3.8)
        }
        at100FullCapMah?.takeIf { it in (designMah * 0.45)..(designMah * 1.15) }?.let {
            weighted += Triple("100% Charge Counter", it, 3.2)
        }
        measuredFullCapMah?.takeIf { it in (designMah * 0.45)..(designMah * 1.15) }?.let {
            weighted += Triple("Charge Sessions", it, 2.0)
        }

        // Live charge counter (only fallback when no stronger reading exists, or light weight at high level)
        if (snapshot?.chargeCounterMah != null && snapshot.level >= 25) {
            val fixedCc = normalizeChargeCounterForDualCell(
                rawMah = snapshot.chargeCounterMah,
                level = snapshot.level,
                designMah = designMah,
                isDualCellHint = isDualHint
            )
            val est = fixedCc / (snapshot.level / 100.0)
            if (est in (designMah * 0.48)..(designMah * 1.12)) {
                val w = if (snapshot.level >= 95) 1.6 else if (weighted.isEmpty()) 1.0 else 0.4
                weighted += Triple("Live Counter", est, w)
            }
        }

        val fullCapMah: Double?
        val sourceLabel: String
        val confidenceLabel: String
        val combinedNote: String

        if (weighted.isEmpty()) {
            fullCapMah = null
            sourceLabel = "Needs 100% charge"
            confidenceLabel = "Collecting"
            combinedNote = "Charge to 100% once (leave plugged in 15–30 min after 100%) or run a Discharge Test."
        } else if (settings.manualFullCapacityMah in 500..25_000) {
            fullCapMah = settings.manualFullCapacityMah.toDouble()
            sourceLabel = "Manual / Calibrated"
            confidenceLabel = "User-entered"
            combinedNote = "Using your manual calibrated full capacity override."
        } else {
            val wSum = weighted.sumOf { it.third }
            fullCapMah = weighted.sumOf { it.second * it.third } / wSum
            sourceLabel = if (weighted.size == 1) weighted.first().first else "Combined (${weighted.size} methods)"
            confidenceLabel = when {
                weighted.size >= 3 || wSum >= 6.0 -> "High"
                weighted.size == 2 || wSum >= 3.0 -> "Medium"
                else -> "Approximate"
            }
            combinedNote = "Sources: " + weighted.joinToString(", ") { it.first }
        }

        val healthPct = when {
            dumpsys?.savedAsocPercent != null && settings.manualFullCapacityMah <= 0 && weighted.size <= 1 ->
                dumpsys.savedAsocPercent.toDouble().coerceIn(0.0, 100.0)
            fullCapMah != null && designMah > 0 ->
                ((fullCapMah / designMah) * 100.0).coerceIn(0.0, 105.0)
            else -> null
        }

        val wearPct = healthPct?.let { (100.0 - it).coerceAtLeast(0.0) }
        val cycles = when {
            settings.manualCycleCount >= 0 -> settings.manualCycleCount
            snapshot?.cycleCount != null -> snapshot.cycleCount
            dumpsys?.cycleCount != null -> dumpsys.cycleCount
            else -> null
        }

        return HealthEstimate(
            designCapacityMah = designMah,
            estimatedFullCapacityMah = fullCapMah,
            healthPercent = healthPct,
            wearPercent = wearPct,
            cycleCount = cycles,
            appCountedCycles = appCountedCycles,
            settingsReportedHealthPercent = settings.settingsHealthPercent.takeIf { it in 1..100 },
            sourceLabel = sourceLabel,
            confidenceLabel = confidenceLabel,
            methodsUsed = weighted.size,
            combinedNote = combinedNote
        )
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun readPermissionChecklist(context: Context): PermissionChecklist {
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val usage = hasUsageStatsPermission(context)
        val writeSettings = android.provider.Settings.System.canWrite(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val ignoreOpt = pm.isIgnoringBatteryOptimizations(context.packageName)
        val batteryStats = context.checkSelfPermission(android.Manifest.permission.BATTERY_STATS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val dump = context.checkSelfPermission(android.Manifest.permission.DUMP) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val interactUsers = context.checkSelfPermission("android.permission.INTERACT_ACROSS_USERS") ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val shizukuState = com.riyal.batteryhealth.shizuku.ShizukuHelper.getState(context)

        return PermissionChecklist(
            notificationsGranted = notif,
            usageAccessGranted = usage,
            writeSettingsGranted = writeSettings,
            ignoringBatteryOptimizations = ignoreOpt,
            batteryStatsGranted = batteryStats,
            dumpGranted = dump,
            interactAcrossUsersGranted = interactUsers,
            shizukuStatusLabel = shizukuState.label,
            shizukuGranted = shizukuState == com.riyal.batteryhealth.shizuku.ShizukuState.GRANTED
        )
    }

    fun readTopForegroundApps(context: Context, maxItems: Int = 8): List<AppUsageEntry> {
        if (!hasUsageStatsPermission(context)) return emptyList()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - 24L * 60L * 60L * 1000L
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end) ?: return emptyList()
        val pm = context.packageManager
        return stats
            .filter { it.totalTimeInForeground > 60_000L }
            .groupBy { it.packageName }
            .mapValues { (_, list) -> list.sumOf { it.totalTimeInForeground } }
            .entries
            .sortedByDescending { it.value }
            .take(maxItems)
            .map { (pkg, ms) ->
                val label = runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() && it != pkg }
                }.getOrNull() ?: friendlyPackageLabel(pkg)
                AppUsageEntry(packageName = pkg, label = label, durationMs = ms)
            }
    }

    private fun friendlyPackageLabel(pkg: String): String {
        val last = pkg.substringAfterLast('.').replace(Regex("[-_]"), " ")
        return if (last.equals("android", true) || last.length < 2) {
            pkg.split('.').getOrNull(1)?.replaceFirstChar { it.uppercase() } ?: pkg
        } else {
            last.replaceFirstChar { it.uppercase() }
        }
    }

    fun formatTemperature(tempC: Float, useFahrenheit: Boolean): String {
        return if (useFahrenheit) {
            "%.1f °F".format(Locale.US, tempC * 9f / 5f + 32f)
        } else {
            "%.1f °C".format(Locale.US, tempC)
        }
    }

    fun statusLabel(code: Int): String = when (code) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
        BatteryManager.BATTERY_STATUS_FULL -> "Full"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
        else -> "Unknown"
    }

    fun healthLabel(code: Int): String = when (code) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        else -> "Unknown"
    }

    fun pluggedLabel(code: Int): String = when (code) {
        BatteryManager.BATTERY_PLUGGED_AC -> "AC Adapter"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
        else -> if (code != 0) "External" else "Battery"
    }

    private fun chargingPolicyLabel(code: Int): String = when (code) {
        1 -> "Normal"
        2 -> "Adaptive"
        3 -> "Long-life"
        else -> "Standard"
    }

    fun buildTextReport(
        snapshot: BatterySnapshot?,
        health: HealthEstimate?,
        sessions: List<ChargeSession>,
        settings: AppSettings
    ): String = buildString {
        appendLine("Riyal Battery Health Report")
        appendLine("===========================")
        if (snapshot != null) {
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
            appendLine("Level: ${snapshot.level}% (${snapshot.statusText}, ${snapshot.pluggedText})")
            appendLine("OS Health Status: ${snapshot.healthText}")
            appendLine("Temperature: ${formatTemperature(snapshot.temperatureC, settings.useFahrenheit)}")
            appendLine("Voltage: ${snapshot.voltageMv} mV (%.3f V)".format(Locale.US, snapshot.voltageVolts))
            appendLine("Current: ${snapshot.currentNowMa?.let { "%.0f mA".format(Locale.US, it) } ?: "N/A"}")
            appendLine("Power: ${snapshot.powerWatts?.let { "%.2f W".format(Locale.US, it) } ?: "N/A"}")
            appendLine("Technology: ${snapshot.technology}")
        }
        if (health != null) {
            appendLine()
            appendLine("Health Estimate")
            appendLine("---------------")
            appendLine("Design Capacity: ${health.designCapacityMah.toInt()} mAh")
            appendLine(
                "Estimated Full Capacity: ${
                    health.estimatedFullCapacityMah?.let { "${it.toInt()} mAh" } ?: "Collecting"
                }"
            )
            appendLine(
                "Health %: ${
                    health.healthPercent?.let { "%.1f%% (Wear: %.1f%%)".format(Locale.US, it, health.wearPercent ?: 0.0) }
                        ?: "Collecting"
                }"
            )
            appendLine("Cycle Count: ${health.cycleCount?.toString() ?: "Not exposed"}")
            appendLine("Source: ${health.sourceLabel} (${health.confidenceLabel})")
        }
        if (sessions.isNotEmpty()) {
            appendLine()
            appendLine("Recent Charging Sessions (${sessions.size})")
            appendLine("----------------------------")
            sessions.take(10).forEach { s ->
                val durMin = ((s.endTimeMs - s.startTimeMs) / 60_000L).coerceAtLeast(1)
                appendLine(
                    "• ${s.startLevel}% → ${s.endLevel}% (${durMin}m, ${s.source}, peak %.1f W, peak %s)"
                        .format(Locale.US, s.peakWatts, formatTemperature(s.peakTempC, settings.useFahrenheit))
                )
            }
        }
    }
}
