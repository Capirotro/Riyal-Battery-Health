package com.riyal.batteryhealth.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class BatteryRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("riyal_battery_health_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val themeName = prefs.getString(KEY_THEME, ThemeMode.SUNSET.name) ?: ThemeMode.SUNSET.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SUNSET)
        val styleName = prefs.getString(KEY_UI_STYLE, UiStyle.LIQUID_GLASS.name) ?: UiStyle.LIQUID_GLASS.name
        val uiStyle = runCatching { UiStyle.valueOf(styleName) }.getOrDefault(UiStyle.LIQUID_GLASS)
        return AppSettings(
            designCapacityMah = prefs.getInt(KEY_DESIGN_CAP, 4500),
            manualFullCapacityMah = prefs.getInt(KEY_MANUAL_FULL_CAP, 0),
            manualCycleCount = prefs.getInt(KEY_MANUAL_CYCLES, -1),
            settingsHealthPercent = prefs.getInt(KEY_SETTINGS_HEALTH, -1),
            useFahrenheit = prefs.getBoolean(KEY_FAHRENHEIT, false),
            invertCurrentSign = prefs.getBoolean(KEY_INVERT_CURRENT, false),
            dualCellMode = prefs.getInt(KEY_DUAL_CELL_MODE, 0),
            themeMode = themeMode,
            uiStyle = uiStyle,
            widgetGlassStyle = prefs.getBoolean(KEY_WIDGET_GLASS, true),
            monitoringEnabled = prefs.getBoolean(KEY_MONITORING, false),
            startOnBoot = prefs.getBoolean(KEY_BOOT, false),
            chargeLimitAlertEnabled = prefs.getBoolean(KEY_CHARGE_ALERT, true),
            chargeLimitPercent = prefs.getInt(KEY_CHARGE_LIMIT, 80),
            highTempAlertEnabled = prefs.getBoolean(KEY_TEMP_ALERT, true),
            highTempThresholdC = prefs.getInt(KEY_TEMP_THRESHOLD, 42),
            lowBatteryAlertEnabled = prefs.getBoolean(KEY_LOW_ALERT, true),
            lowBatteryThresholdPercent = prefs.getInt(KEY_LOW_THRESHOLD, 20)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putInt(KEY_DESIGN_CAP, s.designCapacityMah)
            .putInt(KEY_MANUAL_FULL_CAP, s.manualFullCapacityMah)
            .putInt(KEY_MANUAL_CYCLES, s.manualCycleCount)
            .putInt(KEY_SETTINGS_HEALTH, s.settingsHealthPercent)
            .putBoolean(KEY_FAHRENHEIT, s.useFahrenheit)
            .putBoolean(KEY_INVERT_CURRENT, s.invertCurrentSign)
            .putInt(KEY_DUAL_CELL_MODE, s.dualCellMode)
            .putString(KEY_THEME, s.themeMode.name)
            .putString(KEY_UI_STYLE, s.uiStyle.name)
            .putBoolean(KEY_WIDGET_GLASS, s.widgetGlassStyle)
            .putBoolean(KEY_MONITORING, s.monitoringEnabled)
            .putBoolean(KEY_BOOT, s.startOnBoot)
            .putBoolean(KEY_CHARGE_ALERT, s.chargeLimitAlertEnabled)
            .putInt(KEY_CHARGE_LIMIT, s.chargeLimitPercent)
            .putBoolean(KEY_TEMP_ALERT, s.highTempAlertEnabled)
            .putInt(KEY_TEMP_THRESHOLD, s.highTempThresholdC)
            .putBoolean(KEY_LOW_ALERT, s.lowBatteryAlertEnabled)
            .putInt(KEY_LOW_THRESHOLD, s.lowBatteryThresholdPercent)
            .apply()
    }

    fun isDesignCapacityInitialized(): Boolean = prefs.contains(KEY_DESIGN_CAP)

    fun saveMeasuredFullCapacityMah(value: Double) {
        prefs.edit().putFloat(KEY_MEASURED_FULL_CAP, value.toFloat()).apply()
    }

    fun loadMeasuredFullCapacityMah(): Double? {
        return if (prefs.contains(KEY_MEASURED_FULL_CAP)) {
            prefs.getFloat(KEY_MEASURED_FULL_CAP, 0f).toDouble().takeIf { it > 0 }
        } else {
            null
        }
    }

    fun loadAppCountedCycles(): Double = prefs.getFloat(KEY_APP_CYCLES, 0f).toDouble()

    fun addAppChargedPercent(deltaPercent: Int): Double {
        if (deltaPercent <= 0) return loadAppCountedCycles()
        val updated = (loadAppCountedCycles() + (deltaPercent / 100.0)).coerceAtLeast(0.0)
        prefs.edit().putFloat(KEY_APP_CYCLES, updated.toFloat()).apply()
        return updated
    }

    fun saveDumpsysRaw(text: String) {
        prefs.edit().putString(KEY_DUMPSYS_RAW, text.take(32_000)).apply()
    }

    fun loadDumpsysRaw(): String = prefs.getString(KEY_DUMPSYS_RAW, "") ?: ""

    fun loadSessions(): List<ChargeSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val appsArr = o.optJSONArray("topApps")
                    val apps = if (appsArr != null) {
                        List(appsArr.length()) { idx -> appsArr.optString(idx) }.filter { it.isNotBlank() }
                    } else {
                        emptyList()
                    }
                    add(
                        ChargeSession(
                            id = o.getLong("id"),
                            startTimeMs = o.getLong("startTimeMs"),
                            endTimeMs = o.getLong("endTimeMs"),
                            startLevel = o.getInt("startLevel"),
                            endLevel = o.getInt("endLevel"),
                            gainedMah = if (o.has("gainedMah") && !o.isNull("gainedMah")) {
                                o.getDouble("gainedMah")
                            } else {
                                null
                            },
                            avgWatts = o.optDouble("avgWatts", 0.0),
                            peakWatts = o.optDouble("peakWatts", 0.0),
                            peakTempC = o.optDouble("peakTempC", 0.0).toFloat(),
                            source = o.optString("source", "External"),
                            topApps = apps
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSessions(sessions: List<ChargeSession>) {
        val arr = JSONArray()
        sessions.take(MAX_SESSIONS).forEach { s ->
            val o = JSONObject()
                .put("id", s.id)
                .put("startTimeMs", s.startTimeMs)
                .put("endTimeMs", s.endTimeMs)
                .put("startLevel", s.startLevel)
                .put("endLevel", s.endLevel)
                .put("avgWatts", s.avgWatts)
                .put("peakWatts", s.peakWatts)
                .put("peakTempC", s.peakTempC.toDouble())
                .put("source", s.source)
                .put("topApps", JSONArray(s.topApps))
            if (s.gainedMah != null) o.put("gainedMah", s.gainedMah)
            arr.put(o)
        }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    fun appendSession(session: ChargeSession): List<ChargeSession> {
        val updated = listOf(session) + loadSessions()
        saveSessions(updated)
        return updated.take(MAX_SESSIONS)
    }

    fun deleteSession(id: Long): List<ChargeSession> {
        val updated = loadSessions().filterNot { it.id == id }
        saveSessions(updated)
        return updated
    }

    fun loadHealthHistory(): List<HealthHistoryEntry> {
        val raw = prefs.getString(KEY_HEALTH_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                HealthHistoryEntry(
                    timestampMs = o.getLong("t"),
                    healthPercent = o.getDouble("hp"),
                    estimatedMah = o.getDouble("est"),
                    designMah = o.getDouble("des"),
                    cyclesApp = o.optDouble("cy", 0.0),
                    source = o.optString("src", "Measured")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveHealthHistory(entries: List<HealthHistoryEntry>) {
        val arr = JSONArray()
        entries.takeLast(60).forEach {
            arr.put(
                JSONObject()
                    .put("t", it.timestampMs)
                    .put("hp", it.healthPercent)
                    .put("est", it.estimatedMah)
                    .put("des", it.designMah)
                    .put("cy", it.cyclesApp)
                    .put("src", it.source)
            )
        }
        prefs.edit().putString(KEY_HEALTH_HISTORY, arr.toString()).apply()
    }

    fun deleteHealthHistoryEntry(timestampMs: Long): List<HealthHistoryEntry> {
        val updated = loadHealthHistory().filterNot { it.timestampMs == timestampMs }
        saveHealthHistory(updated)
        return updated
    }

    fun recordHealthSnapshot(entry: HealthHistoryEntry) {
        val existing = loadHealthHistory().toMutableList()
        val last = existing.lastOrNull()
        // Record at most once per 6 hours unless capacity changed meaningfully
        if (last != null && entry.timestampMs - last.timestampMs < 6L * 3600_000L &&
            kotlin.math.abs(entry.healthPercent - last.healthPercent) < 0.5
        ) {
            return
        }
        existing.add(entry)
        saveHealthHistory(existing)
    }

    fun loadUnplugStats(): UnplugStats {
        return UnplugStats(
            unpluggedAtMs = prefs.getLong(KEY_UNPLUG_AT, 0L),
            unpluggedLevel = prefs.getInt(KEY_UNPLUG_LEVEL, 100),
            screenOnMs = prefs.getLong(KEY_UNPLUG_SOT, 0L),
            screenOffMs = prefs.getLong(KEY_UNPLUG_SOFF, 0L),
            deepSleepMs = prefs.getLong(KEY_UNPLUG_DEEP_SLEEP, 0L),
            wifiMs = prefs.getLong(KEY_UNPLUG_WIFI, 0L),
            mobileDataMs = prefs.getLong(KEY_UNPLUG_CELL, 0L),
            screenOnWifiMs = prefs.getLong(KEY_UNPLUG_ON_WIFI, 0L),
            screenOnMobileMs = prefs.getLong(KEY_UNPLUG_ON_CELL, 0L),
            screenOffWifiMs = prefs.getLong(KEY_UNPLUG_OFF_WIFI, 0L),
            screenOffMobileMs = prefs.getLong(KEY_UNPLUG_OFF_CELL, 0L),
            screenOnDrainPct = prefs.getInt(KEY_UNPLUG_ON_DRAIN, 0),
            screenOffDrainPct = prefs.getInt(KEY_UNPLUG_OFF_DRAIN, 0),
            wifiDataBytes = prefs.getLong(KEY_UNPLUG_WIFI_BYTES, 0L),
            mobileDataBytes = prefs.getLong(KEY_UNPLUG_CELL_BYTES, 0L)
        )
    }

    fun saveUnplugStats(u: UnplugStats) {
        prefs.edit()
            .putLong(KEY_UNPLUG_AT, u.unpluggedAtMs)
            .putInt(KEY_UNPLUG_LEVEL, u.unpluggedLevel)
            .putLong(KEY_UNPLUG_SOT, u.screenOnMs)
            .putLong(KEY_UNPLUG_SOFF, u.screenOffMs)
            .putLong(KEY_UNPLUG_DEEP_SLEEP, u.deepSleepMs)
            .putLong(KEY_UNPLUG_WIFI, u.wifiMs)
            .putLong(KEY_UNPLUG_CELL, u.mobileDataMs)
            .putLong(KEY_UNPLUG_ON_WIFI, u.screenOnWifiMs)
            .putLong(KEY_UNPLUG_ON_CELL, u.screenOnMobileMs)
            .putLong(KEY_UNPLUG_OFF_WIFI, u.screenOffWifiMs)
            .putLong(KEY_UNPLUG_OFF_CELL, u.screenOffMobileMs)
            .putInt(KEY_UNPLUG_ON_DRAIN, u.screenOnDrainPct)
            .putInt(KEY_UNPLUG_OFF_DRAIN, u.screenOffDrainPct)
            .putLong(KEY_UNPLUG_WIFI_BYTES, u.wifiDataBytes)
            .putLong(KEY_UNPLUG_CELL_BYTES, u.mobileDataBytes)
            .apply()
    }

    /**
     * Deduplicated unplug/SOT/Screen-Off/Wi-Fi/Mobile Data/Bytes/Overnight Drain tracker.
     * Safe to call simultaneously from RiyalApp, BatteryMonitorService, and MonitorJob!
     */
    fun advanceUnplugTracking(
        nowMs: Long,
        level: Int,
        isCharging: Boolean,
        isScreenOn: Boolean,
        networkLabel: String
    ): UnplugStats {
        val prevTick = prefs.getLong(KEY_LAST_UNPLUG_TICK, 0L)
        val prevChg = prefs.getBoolean(KEY_LAST_UNPLUG_CHG, isCharging)
        val prevLvl = prefs.getInt(KEY_LAST_UNPLUG_LVL, level)
        val (curTotalBytes, curMobileBytes) = BatteryReader.readCurrentTrafficBytes()
        val prevTotalBytes = prefs.getLong(KEY_LAST_TRAFFIC_TOTAL, curTotalBytes)
        val prevMobileBytes = prefs.getLong(KEY_LAST_TRAFFIC_MOBILE, curMobileBytes)
        val curDeepSleepTotal = (android.os.SystemClock.elapsedRealtime() - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L)
        val prevDeepSleepTotal = prefs.getLong(KEY_LAST_DEEP_SLEEP_SYS, curDeepSleepTotal)
        var u = loadUnplugStats()

        // Just unplugged: reset session counters and traffic/sleep baselines
        if (prevChg && !isCharging) {
            u = UnplugStats(unpluggedAtMs = nowMs, unpluggedLevel = level)
            saveUnplugStats(u)
            prefs.edit()
                .putLong(KEY_LAST_UNPLUG_TICK, nowMs)
                .putBoolean(KEY_LAST_UNPLUG_CHG, false)
                .putInt(KEY_LAST_UNPLUG_LVL, level)
                .putLong(KEY_LAST_TRAFFIC_TOTAL, curTotalBytes)
                .putLong(KEY_LAST_TRAFFIC_MOBILE, curMobileBytes)
                .putLong(KEY_LAST_DEEP_SLEEP_SYS, curDeepSleepTotal)
                .apply()
            return u
        }

        // Just plugged back in -> check overnight drain summary (also works for late sleepers!)
        if (!prevChg && isCharging) {
            val totalMin = if (u.unpluggedAtMs > 0L) (nowMs - u.unpluggedAtMs) / 60_000L else 0L
            val offMin = u.screenOffMs / 60_000L
            val drop = (u.unpluggedLevel - level).coerceAtLeast(0)
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val qualified = (totalMin >= 60 && hour in 4..14) || totalMin >= 180 || offMin >= 120
            if (u.unpluggedAtMs > 0L && qualified && drop >= 0) {
                val rate = if (totalMin > 0) drop.toDouble() / (totalMin / 60.0) else 0.0
                saveOvernightSummary(
                    OvernightDrainSummary(
                        dateMs = nowMs,
                        durationMinutes = totalMin,
                        startLevel = u.unpluggedLevel,
                        endLevel = level,
                        dropPercent = drop,
                        ratePerHour = rate
                    )
                )
            }
            prefs.edit()
                .putLong(KEY_LAST_UNPLUG_TICK, nowMs)
                .putBoolean(KEY_LAST_UNPLUG_CHG, true)
                .putInt(KEY_LAST_UNPLUG_LVL, level)
                .putLong(KEY_LAST_TRAFFIC_TOTAL, curTotalBytes)
                .putLong(KEY_LAST_TRAFFIC_MOBILE, curMobileBytes)
                .putLong(KEY_LAST_DEEP_SLEEP_SYS, curDeepSleepTotal)
                .apply()
            return u
        }

        // Seed initial baseline if never initialized yet
        if (u.unpluggedAtMs == 0L) {
            u = u.copy(unpluggedAtMs = nowMs, unpluggedLevel = level)
            saveUnplugStats(u)
        }

        val deltaMs = if (prevTick > 0L && nowMs > prevTick) (nowMs - prevTick).coerceAtMost(30L * 60_000L) else 0L
        val levelDrop = if (!isCharging && prevLvl > level && (prevLvl - level) <= 20) (prevLvl - level) else 0
        val deltaDeep = if (curDeepSleepTotal >= prevDeepSleepTotal) {
            (curDeepSleepTotal - prevDeepSleepTotal).coerceAtMost(deltaMs.coerceAtLeast(0L))
        } else 0L

        // Compute reboot-safe network byte deltas
        val deltaTotal = if (curTotalBytes >= 0L && prevTotalBytes >= 0L && curTotalBytes >= prevTotalBytes) {
            (curTotalBytes - prevTotalBytes).coerceAtMost(10L * 1024L * 1024L * 1024L)
        } else 0L
        val deltaMobile = if (curMobileBytes >= 0L && prevMobileBytes >= 0L && curMobileBytes >= prevMobileBytes) {
            (curMobileBytes - prevMobileBytes).coerceAtMost(deltaTotal)
        } else 0L
        val deltaWifi = (deltaTotal - deltaMobile).coerceAtLeast(0L)

        if (!isCharging && (deltaMs >= 1_000L || levelDrop > 0 || deltaTotal > 0L)) {
            val onWifi = isScreenOn && networkLabel == "Wi-Fi"
            val onCell = isScreenOn && networkLabel == "Mobile Data"
            val offWifi = !isScreenOn && networkLabel == "Wi-Fi"
            val offCell = !isScreenOn && networkLabel == "Mobile Data"
            u = u.copy(
                screenOnMs = u.screenOnMs + if (isScreenOn) deltaMs else 0L,
                screenOffMs = u.screenOffMs + if (!isScreenOn) deltaMs else 0L,
                deepSleepMs = u.deepSleepMs + if (!isScreenOn) deltaDeep else 0L,
                wifiMs = u.wifiMs + if (networkLabel == "Wi-Fi") deltaMs else 0L,
                mobileDataMs = u.mobileDataMs + if (networkLabel == "Mobile Data") deltaMs else 0L,
                screenOnWifiMs = u.screenOnWifiMs + if (onWifi) deltaMs else 0L,
                screenOnMobileMs = u.screenOnMobileMs + if (onCell) deltaMs else 0L,
                screenOffWifiMs = u.screenOffWifiMs + if (offWifi) deltaMs else 0L,
                screenOffMobileMs = u.screenOffMobileMs + if (offCell) deltaMs else 0L,
                screenOnDrainPct = u.screenOnDrainPct + if (isScreenOn) levelDrop else 0,
                screenOffDrainPct = u.screenOffDrainPct + if (!isScreenOn) levelDrop else 0,
                wifiDataBytes = u.wifiDataBytes + deltaWifi,
                mobileDataBytes = u.mobileDataBytes + deltaMobile
            )
            saveUnplugStats(u)
        } else if (isCharging && deltaMs >= 1_000L && u.screenOnMs == 0L && u.wifiMs == 0L && u.mobileDataMs == 0L) {
            u = u.copy(
                wifiDataBytes = u.wifiDataBytes + deltaWifi,
                mobileDataBytes = u.mobileDataBytes + deltaMobile
            )
            saveUnplugStats(u)
        }

        prefs.edit()
            .putLong(KEY_LAST_UNPLUG_TICK, nowMs)
            .putBoolean(KEY_LAST_UNPLUG_CHG, isCharging)
            .putInt(KEY_LAST_UNPLUG_LVL, level)
            .putLong(KEY_LAST_TRAFFIC_TOTAL, curTotalBytes)
            .putLong(KEY_LAST_TRAFFIC_MOBILE, curMobileBytes)
            .putLong(KEY_LAST_DEEP_SLEEP_SYS, curDeepSleepTotal)
            .apply()
        return u
    }

    fun loadOvernightSummary(): OvernightDrainSummary? {
        val raw = prefs.getString(KEY_OVERNIGHT, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            OvernightDrainSummary(
                dateMs = o.getLong("dateMs"),
                durationMinutes = o.getLong("durationMinutes"),
                startLevel = o.getInt("startLevel"),
                endLevel = o.getInt("endLevel"),
                dropPercent = o.getInt("dropPercent"),
                ratePerHour = o.getDouble("ratePerHour")
            )
        }.getOrNull()
    }

    fun saveOvernightSummary(summary: OvernightDrainSummary) {
        val o = JSONObject()
            .put("dateMs", summary.dateMs)
            .put("durationMinutes", summary.durationMinutes)
            .put("startLevel", summary.startLevel)
            .put("endLevel", summary.endLevel)
            .put("dropPercent", summary.dropPercent)
            .put("ratePerHour", summary.ratePerHour)
        prefs.edit().putString(KEY_OVERNIGHT, o.toString()).apply()
    }

    fun saveChargerTest(result: ChargerTestResult) {
        val o = JSONObject()
            .put("ts", result.timestampMs)
            .put("dur", result.durationSeconds)
            .put("avgW", result.avgWatts)
            .put("peakW", result.peakWatts)
            .put("avgMa", result.avgMa)
            .put("vStart", result.startVoltageMv)
            .put("vEnd", result.endVoltageMv)
            .put("vMin", result.minVoltageMv)
            .put("vMax", result.maxVoltageMv)
            .put("tempRise", result.tempRiseC.toDouble())
            .put("rating", result.ratingLabel)
            .put("note", result.note)
            .put("dualMult", result.dualCellMult)
            .put("level", result.batteryLevel)
            .put("tempC", result.tempC.toDouble())
        if (result.estToFullMinutes != null) o.put("estFull", result.estToFullMinutes)
        prefs.edit().putString(KEY_CHARGER_TEST, o.toString()).apply()
    }

    fun loadChargerTest(): ChargerTestResult? {
        val raw = prefs.getString(KEY_CHARGER_TEST, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val vStart = o.getInt("vStart")
            val vEnd = o.getInt("vEnd")
            ChargerTestResult(
                timestampMs = o.getLong("ts"),
                durationSeconds = o.getInt("dur"),
                avgWatts = o.getDouble("avgW"),
                peakWatts = o.getDouble("peakW"),
                avgMa = o.getDouble("avgMa"),
                startVoltageMv = vStart,
                endVoltageMv = vEnd,
                minVoltageMv = o.optInt("vMin", minOf(vStart, vEnd)),
                maxVoltageMv = o.optInt("vMax", maxOf(vStart, vEnd)),
                tempRiseC = o.optDouble("tempRise", 0.0).toFloat(),
                estToFullMinutes = if (o.has("estFull") && !o.isNull("estFull")) o.optInt("estFull") else null,
                ratingLabel = o.getString("rating"),
                note = o.optString("note", ""),
                dualCellMult = o.optDouble("dualMult", 1.0),
                batteryLevel = o.optInt("level", 0),
                tempC = o.optDouble("tempC", 0.0).toFloat()
            )
        }.getOrNull()
    }

    /** Deduplicated real-time partial charge cycle tracker safe across both foreground & service. */
    fun observeLevelForCycleCount(level: Int, isCharging: Boolean): Double {
        val lastLvl = prefs.getInt(KEY_LAST_LEVEL, -1)
        val lastChg = prefs.getBoolean(KEY_LAST_CHARGING, false)
        var cycles = loadAppCountedCycles()
        if (lastLvl in 0..100 && lastChg && isCharging && level > lastLvl && (level - lastLvl) <= 15) {
            cycles = addAppChargedPercent(level - lastLvl)
        }
        prefs.edit()
            .putInt(KEY_LAST_LEVEL, level)
            .putBoolean(KEY_LAST_CHARGING, isCharging)
            .apply()
        return cycles
    }

    fun exportBackupJson(snapshot: BatterySnapshot?, health: HealthEstimate?): String {
        val root = JSONObject()
        root.put("app", "Riyal Battery Health")
        root.put("schema", 3)
        root.put("exportedAt", System.currentTimeMillis())

        val s = loadSettings()
        root.put(
            "settings",
            JSONObject()
                .put("designCapacityMah", s.designCapacityMah)
                .put("manualFullCapacityMah", s.manualFullCapacityMah)
                .put("manualCycleCount", s.manualCycleCount)
                .put("settingsHealthPercent", s.settingsHealthPercent)
                .put("useFahrenheit", s.useFahrenheit)
                .put("invertCurrentSign", s.invertCurrentSign)
                .put("themeMode", s.themeMode.name)
                .put("uiStyle", s.uiStyle.name)
                .put("dualCellMode", s.dualCellMode)
                .put("widgetGlassStyle", s.widgetGlassStyle)
                .put("chargeLimitAlertEnabled", s.chargeLimitAlertEnabled)
                .put("chargeLimitPercent", s.chargeLimitPercent)
                .put("highTempAlertEnabled", s.highTempAlertEnabled)
                .put("highTempThresholdC", s.highTempThresholdC)
                .put("lowBatteryAlertEnabled", s.lowBatteryAlertEnabled)
                .put("lowBatteryThresholdPercent", s.lowBatteryThresholdPercent)
        )
        root.put("appCountedCycles", loadAppCountedCycles())
        loadMeasuredFullCapacityMah()?.let { root.put("measuredFullCapacityMah", it) }

        val sessionsArr = JSONArray()
        loadSessions().forEach { cs ->
            sessionsArr.put(
                JSONObject()
                    .put("id", cs.id)
                    .put("startTimeMs", cs.startTimeMs)
                    .put("endTimeMs", cs.endTimeMs)
                    .put("startLevel", cs.startLevel)
                    .put("endLevel", cs.endLevel)
                    .put("gainedMah", cs.gainedMah)
                    .put("avgWatts", cs.avgWatts)
                    .put("peakWatts", cs.peakWatts)
                    .put("peakTempC", cs.peakTempC.toDouble())
                    .put("source", cs.source)
                    .put("topApps", JSONArray(cs.topApps))
            )
        }
        root.put("sessions", sessionsArr)

        val histArr = JSONArray()
        loadHealthHistory().forEach {
            histArr.put(
                JSONObject()
                    .put("t", it.timestampMs)
                    .put("hp", it.healthPercent)
                    .put("est", it.estimatedMah)
                    .put("des", it.designMah)
                    .put("cy", it.cyclesApp)
            )
        }
        root.put("healthHistory", histArr)

        if (snapshot != null) {
            root.put(
                "latestSnapshot",
                JSONObject()
                    .put("level", snapshot.level)
                    .put("status", snapshot.statusText)
                    .put("voltageMv", snapshot.voltageMv)
                    .put("temperatureC", snapshot.temperatureC.toDouble())
                    .put("powerWatts", snapshot.powerWatts)
                    .put("cycleCount", snapshot.cycleCount)
            )
        }
        if (health != null) {
            root.put(
                "latestHealth",
                JSONObject()
                    .put("healthPercent", health.healthPercent)
                    .put("estimatedFullCapacityMah", health.estimatedFullCapacityMah)
                    .put("designCapacityMah", health.designCapacityMah)
                    .put("settingsReportedHealthPercent", health.settingsReportedHealthPercent)
            )
        }
        return root.toString(2)
    }

    fun importBackupJson(rawJson: String): Result<Int> {
        return runCatching {
            val root = JSONObject(rawJson)
            root.optJSONObject("settings")?.let { so ->
                val cur = loadSettings()
                val theme = runCatching { ThemeMode.valueOf(so.optString("themeMode", cur.themeMode.name)) }
                    .getOrDefault(cur.themeMode)
                val uiStyle = runCatching { UiStyle.valueOf(so.optString("uiStyle", cur.uiStyle.name)) }
                    .getOrDefault(cur.uiStyle)
                saveSettings(
                    cur.copy(
                        designCapacityMah = so.optInt("designCapacityMah", cur.designCapacityMah),
                        manualFullCapacityMah = so.optInt("manualFullCapacityMah", cur.manualFullCapacityMah),
                        manualCycleCount = so.optInt("manualCycleCount", cur.manualCycleCount),
                        settingsHealthPercent = so.optInt("settingsHealthPercent", cur.settingsHealthPercent),
                        useFahrenheit = so.optBoolean("useFahrenheit", cur.useFahrenheit),
                        invertCurrentSign = so.optBoolean("invertCurrentSign", cur.invertCurrentSign),
                        dualCellMode = so.optInt("dualCellMode", cur.dualCellMode),
                        themeMode = theme,
                        uiStyle = uiStyle,
                        widgetGlassStyle = so.optBoolean("widgetGlassStyle", cur.widgetGlassStyle),
                        chargeLimitAlertEnabled = so.optBoolean("chargeLimitAlertEnabled", cur.chargeLimitAlertEnabled),
                        chargeLimitPercent = so.optInt("chargeLimitPercent", cur.chargeLimitPercent),
                        highTempAlertEnabled = so.optBoolean("highTempAlertEnabled", cur.highTempAlertEnabled),
                        highTempThresholdC = so.optInt("highTempThresholdC", cur.highTempThresholdC),
                        lowBatteryAlertEnabled = so.optBoolean("lowBatteryAlertEnabled", cur.lowBatteryAlertEnabled),
                        lowBatteryThresholdPercent = so.optInt("lowBatteryThresholdPercent", cur.lowBatteryThresholdPercent)
                    )
                )
            }
            if (root.has("appCountedCycles")) {
                prefs.edit().putFloat(KEY_APP_CYCLES, root.optDouble("appCountedCycles", 0.0).toFloat()).apply()
            }
            if (root.has("measuredFullCapacityMah")) {
                saveMeasuredFullCapacityMah(root.optDouble("measuredFullCapacityMah", 0.0))
            }
            var count = 0
            root.optJSONArray("sessions")?.let { arr ->
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val appsArr = o.optJSONArray("topApps")
                        val apps = if (appsArr != null) {
                            List(appsArr.length()) { idx -> appsArr.optString(idx) }.filter { it.isNotBlank() }
                        } else emptyList()
                        add(
                            ChargeSession(
                                id = o.optLong("id", System.currentTimeMillis() + i),
                                startTimeMs = o.optLong("startTimeMs", 0L),
                                endTimeMs = o.optLong("endTimeMs", 0L),
                                startLevel = o.optInt("startLevel", 0),
                                endLevel = o.optInt("endLevel", 0),
                                gainedMah = if (o.has("gainedMah") && !o.isNull("gainedMah")) o.optDouble("gainedMah") else null,
                                avgWatts = o.optDouble("avgWatts", 0.0),
                                peakWatts = o.optDouble("peakWatts", 0.0),
                                peakTempC = o.optDouble("peakTempC", 0.0).toFloat(),
                                source = o.optString("source", "External"),
                                topApps = apps
                            )
                        )
                    }
                }
                saveSessions(list)
                count += list.size
            }
            root.optJSONArray("healthHistory")?.let { arr ->
                prefs.edit().putString(KEY_HEALTH_HISTORY, arr.toString()).apply()
                count += arr.length()
            }
            count
        }
    }

    fun clearHistory() {
        prefs.edit()
            .remove(KEY_SESSIONS)
            .remove(KEY_HEALTH_HISTORY)
            .remove(KEY_MEASURED_FULL_CAP)
            .remove(KEY_DUMPSYS_RAW)
            .remove(KEY_OVERNIGHT)
            .remove(KEY_CHARGER_TEST)
            .apply()
    }

    fun saveLastPairCode(code: String) {
        prefs.edit().putString(KEY_PAIR_CODE, code).apply()
    }

    fun loadLastPairCode(): String = prefs.getString(KEY_PAIR_CODE, "") ?: ""

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    fun setOnboardingCompleted(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val MAX_SESSIONS = 40
        private const val KEY_DESIGN_CAP = "design_capacity_mah"
        private const val KEY_MANUAL_FULL_CAP = "manual_full_capacity_mah"
        private const val KEY_MANUAL_CYCLES = "manual_cycle_count"
        private const val KEY_SETTINGS_HEALTH = "settings_health_percent"
        private const val KEY_MEASURED_FULL_CAP = "measured_full_capacity_mah"
        private const val KEY_APP_CYCLES = "app_counted_cycles"
        private const val KEY_FAHRENHEIT = "use_fahrenheit"
        private const val KEY_INVERT_CURRENT = "invert_current_sign"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_UI_STYLE = "ui_style"
        private const val KEY_WIDGET_GLASS = "widget_glass_style"
        private const val KEY_MONITORING = "monitoring_enabled"
        private const val KEY_BOOT = "start_on_boot"
        private const val KEY_CHARGE_ALERT = "charge_limit_alert_enabled"
        private const val KEY_CHARGE_LIMIT = "charge_limit_percent"
        private const val KEY_TEMP_ALERT = "high_temp_alert_enabled"
        private const val KEY_TEMP_THRESHOLD = "high_temp_threshold_c"
        private const val KEY_LOW_ALERT = "low_battery_alert_enabled"
        private const val KEY_LOW_THRESHOLD = "low_battery_threshold_percent"
        private const val KEY_SESSIONS = "charge_sessions_json"
        private const val KEY_HEALTH_HISTORY = "health_history_json"
        private const val KEY_UNPLUG_AT = "unplug_at_ms"
        private const val KEY_UNPLUG_LEVEL = "unplug_level"
        private const val KEY_UNPLUG_SOT = "unplug_sot_ms"
        private const val KEY_UNPLUG_SOFF = "unplug_soff_ms"
        private const val KEY_UNPLUG_WIFI = "unplug_wifi_ms"
        private const val KEY_UNPLUG_CELL = "unplug_cell_ms"
        private const val KEY_UNPLUG_ON_WIFI = "unplug_on_wifi_ms"
        private const val KEY_UNPLUG_ON_CELL = "unplug_on_cell_ms"
        private const val KEY_UNPLUG_OFF_WIFI = "unplug_off_wifi_ms"
        private const val KEY_UNPLUG_OFF_CELL = "unplug_off_cell_ms"
        private const val KEY_UNPLUG_ON_DRAIN = "unplug_on_drain_pct"
        private const val KEY_UNPLUG_OFF_DRAIN = "unplug_off_drain_pct"
        private const val KEY_UNPLUG_WIFI_BYTES = "unplug_wifi_bytes"
        private const val KEY_UNPLUG_CELL_BYTES = "unplug_cell_bytes"
        private const val KEY_LAST_TRAFFIC_TOTAL = "last_traffic_total_bytes"
        private const val KEY_LAST_TRAFFIC_MOBILE = "last_traffic_mobile_bytes"
        private const val KEY_OVERNIGHT = "overnight_summary_json"
        private const val KEY_CHARGER_TEST = "charger_test_json"
        private const val KEY_DUMPSYS_RAW = "dumpsys_raw"
        private const val KEY_PAIR_CODE = "last_pair_code"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_LAST_LEVEL = "last_obs_level"
        private const val KEY_LAST_CHARGING = "last_obs_charging"
        private const val KEY_DUAL_CELL_MODE = "dual_cell_mode"
        private const val KEY_DETECTED_DUAL_CELL = "detected_dual_cell"
        private const val KEY_LAST_UNPLUG_TICK = "last_unplug_tick_ms"
        private const val KEY_LAST_UNPLUG_CHG = "last_unplug_chg"
        private const val KEY_LAST_UNPLUG_LVL = "last_unplug_lvl"
        private const val KEY_UNPLUG_DEEP_SLEEP = "unplug_deep_sleep_ms"
        private const val KEY_LAST_DEEP_SLEEP_SYS = "last_deep_sleep_sys_ms"
        private const val KEY_LAST_CRASH = "last_crash_trace"
        private const val KEY_AT100_FULL_CAP = "at100_full_cap_mah"
        private const val KEY_AT100_TIME_MS = "at100_full_cap_ts"
        private const val KEY_CARE_DAY = "care_day_key"
        private const val KEY_CARE_AT100_MS = "care_at100_ms"
        private const val KEY_CARE_HIGHTEMP_MS = "care_hightemp_ms"
        private const val KEY_CARE_DEEP_COUNT = "care_deep_count"
        private const val KEY_CARE_LAST_TICK = "care_last_tick_ms"
        private const val KEY_CARE_LAST_LOW = "care_last_was_low"
        private const val KEY_DISCHARGE_JSON = "discharge_test_json"
        private const val KEY_LIFE_JSON = "life_test_json"
    }

    fun isDetectedDualCell(): Boolean =
        prefs.getBoolean(KEY_DETECTED_DUAL_CELL, com.riyal.batteryhealth.nativecore.RustCore.knownDualCellHint)

    fun setDetectedDualCell(value: Boolean) {
        prefs.edit().putBoolean(KEY_DETECTED_DUAL_CELL, value).apply()
    }

    fun saveLastCrashLog(trace: String) {
        prefs.edit().putString(KEY_LAST_CRASH, trace.take(6_000)).commit()
    }

    fun loadLastCrashLog(): String = prefs.getString(KEY_LAST_CRASH, "") ?: ""

    fun clearLastCrashLog() {
        prefs.edit().remove(KEY_LAST_CRASH).apply()
    }

    /** True at-100% charge counter reading (counts extra trickle charge added after hitting 100%). */
    fun saveAt100FullCapMah(mah: Double) {
        if (mah in 500.0..25_000.0) {
            prefs.edit()
                .putFloat(KEY_AT100_FULL_CAP, mah.toFloat())
                .putLong(KEY_AT100_TIME_MS, System.currentTimeMillis())
                .apply()
        }
    }

    fun loadAt100FullCapMah(): Double? {
        return if (prefs.contains(KEY_AT100_FULL_CAP)) {
            prefs.getFloat(KEY_AT100_FULL_CAP, 0f).toDouble().takeIf { it in 500.0..25_000.0 }
        } else null
    }

    /** Daily Battery Care Score: penalizes long time plugged in at 100%, high heat (>=38°C), and deep discharges (<15%). */
    fun advanceCareMetrics(
        nowMs: Long,
        level: Int,
        isCharging: Boolean,
        tempC: Float
    ): CareMetrics {
        val cal = java.util.Calendar.getInstance()
        val todayKey = cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)
        val storedDay = prefs.getInt(KEY_CARE_DAY, todayKey)
        var at100Ms = if (storedDay == todayKey) prefs.getLong(KEY_CARE_AT100_MS, 0L) else 0L
        var highTempMs = if (storedDay == todayKey) prefs.getLong(KEY_CARE_HIGHTEMP_MS, 0L) else 0L
        var deepCount = if (storedDay == todayKey) prefs.getInt(KEY_CARE_DEEP_COUNT, 0) else 0
        val lastTick = prefs.getLong(KEY_CARE_LAST_TICK, 0L)
        val lastLow = prefs.getBoolean(KEY_CARE_LAST_LOW, false)

        val deltaMs = if (lastTick > 0L && nowMs > lastTick) (nowMs - lastTick).coerceAtMost(15L * 60_000L) else 0L
        if (deltaMs >= 1_000L) {
            if (isCharging && level >= 100) at100Ms += deltaMs
            if (tempC >= 38.0f) highTempMs += deltaMs
        }
        val isLow = !isCharging && level <= 15
        if (isLow && !lastLow) deepCount += 1

        prefs.edit()
            .putInt(KEY_CARE_DAY, todayKey)
            .putLong(KEY_CARE_AT100_MS, at100Ms)
            .putLong(KEY_CARE_HIGHTEMP_MS, highTempMs)
            .putInt(KEY_CARE_DEEP_COUNT, deepCount)
            .putLong(KEY_CARE_LAST_TICK, nowMs)
            .putBoolean(KEY_CARE_LAST_LOW, isLow)
            .apply()

        return buildCareMetrics(at100Ms, highTempMs, deepCount)
    }

    fun loadCareMetrics(): CareMetrics {
        val cal = java.util.Calendar.getInstance()
        val todayKey = cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)
        val storedDay = prefs.getInt(KEY_CARE_DAY, todayKey)
        if (storedDay != todayKey) return CareMetrics()
        return buildCareMetrics(
            prefs.getLong(KEY_CARE_AT100_MS, 0L),
            prefs.getLong(KEY_CARE_HIGHTEMP_MS, 0L),
            prefs.getInt(KEY_CARE_DEEP_COUNT, 0)
        )
    }

    private fun buildCareMetrics(at100Ms: Long, highTempMs: Long, deepCount: Int): CareMetrics {
        val at100Min = at100Ms / 60_000.0
        val highTempMin = highTempMs / 60_000.0
        val penalty = (at100Min * 0.25) + (highTempMin * 0.5) + (deepCount * 8.0)
        val score = (100.0 - penalty).toInt().coerceIn(25, 100)
        val grade = when {
            score >= 90 -> "Optimal"
            score >= 75 -> "Good"
            score >= 55 -> "Fair"
            else -> "Needs Care"
        }
        return CareMetrics(
            score = score,
            grade = grade,
            timeAt100TodayMs = at100Ms,
            highTempTodayMs = highTempMs,
            deepDischargeToday = deepCount
        )
    }

    fun saveDischargeTest(t: DischargeTestState) {
        val o = JSONObject()
            .put("active", t.active)
            .put("completed", t.completed)
            .put("startTs", t.startTimeMs)
            .put("startLvl", t.startLevel)
            .put("lastLvl", t.lastLevel)
            .put("disMah", t.dischargedMah)
        t.startChargeCounterMah?.let { o.put("startCc", it) }
        t.lastChargeCounterMah?.let { o.put("lastCc", it) }
        t.resultFullCapMah?.let { o.put("resCap", it) }
        t.resultHealthPct?.let { o.put("resHp", it) }
        prefs.edit().putString(KEY_DISCHARGE_JSON, o.toString()).apply()
    }

    fun loadDischargeTest(): DischargeTestState {
        val raw = prefs.getString(KEY_DISCHARGE_JSON, null) ?: return DischargeTestState()
        return runCatching {
            val o = JSONObject(raw)
            DischargeTestState(
                active = o.optBoolean("active", false),
                completed = o.optBoolean("completed", false),
                startTimeMs = o.optLong("startTs", 0L),
                startLevel = o.optInt("startLvl", 0),
                startChargeCounterMah = if (o.has("startCc")) o.optDouble("startCc") else null,
                lastLevel = o.optInt("lastLvl", 0),
                lastChargeCounterMah = if (o.has("lastCc")) o.optDouble("lastCc") else null,
                dischargedMah = o.optDouble("disMah", 0.0),
                resultFullCapMah = if (o.has("resCap")) o.optDouble("resCap") else null,
                resultHealthPct = if (o.has("resHp")) o.optDouble("resHp") else null
            )
        }.getOrDefault(DischargeTestState())
    }

    fun advanceDischargeTest(
        level: Int,
        fixedChargeCounterMah: Double?,
        designMah: Double
    ): DischargeTestState {
        var t = loadDischargeTest()
        if (!t.active) return t
        val startCc = t.startChargeCounterMah
        val droppedPct = (t.startLevel - level).coerceAtLeast(0)
        val disMah = if (startCc != null && fixedChargeCounterMah != null && startCc > fixedChargeCounterMah) {
            startCc - fixedChargeCounterMah
        } else {
            t.dischargedMah
        }
        val estFull = if (droppedPct >= 5 && disMah > 50.0) {
            (disMah / (droppedPct / 100.0)).takeIf { it in (designMah * 0.45)..(designMah * 1.15) }
        } else t.resultFullCapMah
        val estHp = estFull?.let { ((it / designMah) * 100.0).coerceIn(0.0, 105.0) }
        val completed = level <= 15 && droppedPct >= 25
        t = t.copy(
            lastLevel = level,
            lastChargeCounterMah = fixedChargeCounterMah,
            dischargedMah = disMah,
            resultFullCapMah = estFull,
            resultHealthPct = estHp,
            completed = completed,
            active = !completed
        )
        saveDischargeTest(t)
        return t
    }

    fun saveLifeTest(t: LifeTestState) {
        val o = JSONObject()
            .put("active", t.active)
            .put("startTs", t.startTimeMs)
            .put("startLvl", t.startLevel)
            .put("bri", t.brightnessPercent)
            .put("prevBri", t.savedPrevBrightness)
            .put("prevMode", t.savedPrevAutoMode)
        prefs.edit().putString(KEY_LIFE_JSON, o.toString()).apply()
    }

    fun loadLifeTest(): LifeTestState {
        val raw = prefs.getString(KEY_LIFE_JSON, null) ?: return LifeTestState()
        return runCatching {
            val o = JSONObject(raw)
            LifeTestState(
                active = o.optBoolean("active", false),
                startTimeMs = o.optLong("startTs", 0L),
                startLevel = o.optInt("startLvl", 0),
                brightnessPercent = o.optInt("bri", 50),
                savedPrevBrightness = o.optInt("prevBri", -1),
                savedPrevAutoMode = o.optInt("prevMode", -1)
            )
        }.getOrDefault(LifeTestState())
    }
}
