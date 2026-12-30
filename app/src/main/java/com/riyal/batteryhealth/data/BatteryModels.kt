package com.riyal.batteryhealth.data

enum class ThemeMode(val label: String) {
    SUNSET("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class UiStyle(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    MINIMALIST("Minimalist")
}

data class NetworkDataUsage(
    val wifiBytes24h: Long = 0L,
    val mobileBytes24h: Long = 0L,
    val hasExact24h: Boolean = false
) {
    val totalBytes24h: Long get() = (wifiBytes24h + mobileBytes24h).coerceAtLeast(0L)
}

data class BatterySnapshot(
    val timestampMs: Long,
    val level: Int,
    val scale: Int,
    val statusCode: Int,
    val statusText: String,
    val healthCode: Int,
    val healthText: String,
    val pluggedCode: Int,
    val pluggedText: String,
    val isCharging: Boolean,
    val isPresent: Boolean,
    val technology: String,
    val voltageMv: Int,
    val temperatureC: Float,
    val cpuTempC: Float?,
    val heatLevelText: String,
    val thermalRoomPercent: Int?,
    val rawCurrentNow: Long?,
    val rawCurrentAvg: Long?,
    val currentNowMa: Double?,
    val currentAvgMa: Double?,
    val signedCurrentMa: Double?,
    val powerWatts: Double?,
    val rawPowerWatts: Double?,
    val packVoltageVolts: Double,
    val currentUnitLabel: String,
    val powerMultiplier: Double,
    val chargeCounterMah: Double?,
    val energyCounterNwh: Long?,
    val cycleCount: Int?,
    val chargingStatusText: String?,
    val batteryTypeHint: String,
    val rawFields: List<Pair<String, String>>
) {
    val voltageVolts: Double get() = voltageMv / 1000.0
}

data class BatterySample(
    val timestampMs: Long,
    val level: Int,
    val temperatureC: Float,
    val voltageMv: Int,
    val currentMa: Double,
    val powerWatts: Double,
    val isCharging: Boolean
)

data class ChargeSession(
    val id: Long,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val startLevel: Int,
    val endLevel: Int,
    val gainedMah: Double?,
    val avgWatts: Double,
    val peakWatts: Double,
    val peakTempC: Float,
    val source: String,
    val topApps: List<String> = emptyList()
)

data class HealthHistoryEntry(
    val timestampMs: Long,
    val healthPercent: Double,
    val estimatedMah: Double,
    val designMah: Double,
    val cyclesApp: Double,
    val source: String = "Measured"
)

data class CareMetrics(
    val score: Int = 92,
    val grade: String = "Optimal",
    val timeAt100TodayMs: Long = 0L,
    val highTempTodayMs: Long = 0L,
    val deepDischargeToday: Int = 0
)

data class DischargeTestState(
    val active: Boolean = false,
    val completed: Boolean = false,
    val startTimeMs: Long = 0L,
    val startLevel: Int = 0,
    val startChargeCounterMah: Double? = null,
    val lastLevel: Int = 0,
    val lastChargeCounterMah: Double? = null,
    val dischargedMah: Double = 0.0,
    val resultFullCapMah: Double? = null,
    val resultHealthPct: Double? = null
)

data class LifeTestState(
    val active: Boolean = false,
    val startTimeMs: Long = 0L,
    val startLevel: Int = 0,
    val brightnessPercent: Int = 50,
    val savedPrevBrightness: Int = -1,
    val savedPrevAutoMode: Int = -1
)

data class UnplugStats(
    val unpluggedAtMs: Long = 0L,
    val unpluggedLevel: Int = 100,
    val screenOnMs: Long = 0L,
    val screenOffMs: Long = 0L,
    val deepSleepMs: Long = 0L,
    val wifiMs: Long = 0L,
    val mobileDataMs: Long = 0L,
    val screenOnWifiMs: Long = 0L,
    val screenOnMobileMs: Long = 0L,
    val screenOffWifiMs: Long = 0L,
    val screenOffMobileMs: Long = 0L,
    val screenOnDrainPct: Int = 0,
    val screenOffDrainPct: Int = 0,
    val wifiDataBytes: Long = 0L,
    val mobileDataBytes: Long = 0L
)

data class OvernightDrainSummary(
    val dateMs: Long,
    val durationMinutes: Long,
    val startLevel: Int,
    val endLevel: Int,
    val dropPercent: Int,
    val ratePerHour: Double
)

data class ChargerTestResult(
    val timestampMs: Long,
    val durationSeconds: Int,
    val avgWatts: Double,
    val peakWatts: Double,
    val avgMa: Double,
    val startVoltageMv: Int,
    val endVoltageMv: Int,
    val minVoltageMv: Int = startVoltageMv,
    val maxVoltageMv: Int = endVoltageMv,
    val tempRiseC: Float = 0f,
    val estToFullMinutes: Int? = null,
    val ratingLabel: String,
    val note: String = "",
    val dualCellMult: Double = 1.0,
    val batteryLevel: Int = 0,
    val tempC: Float = 0f
)

data class DumpsysParsed(
    val rawLength: Int,
    val level: Int? = null,
    val voltageMv: Int? = null,
    val temperatureC: Float? = null,
    val chargeCounterMah: Double? = null,
    val cycleCount: Int? = null,
    val healthCode: Int? = null,
    val savedAsocPercent: Int? = null,
    val savedFullCapMah: Double? = null,
    val savedDesignCapMah: Double? = null,
    val firstUseDate: String? = null,
    val manufactureDate: String? = null,
    val notes: List<String> = emptyList()
)

data class SysfsEntry(
    val path: String,
    val value: String
)

data class HealthEstimate(
    val designCapacityMah: Double,
    val estimatedFullCapacityMah: Double?,
    val healthPercent: Double?,
    val wearPercent: Double?,
    val cycleCount: Int?,
    val appCountedCycles: Double,
    val settingsReportedHealthPercent: Int?,
    val sourceLabel: String,
    val confidenceLabel: String,
    val methodsUsed: Int = 0,
    val combinedNote: String = ""
)

data class AppSettings(
    val designCapacityMah: Int = 4500,
    val manualFullCapacityMah: Int = 0,
    val manualCycleCount: Int = -1,
    val settingsHealthPercent: Int = -1, // -1 means not entered / phone doesn't show
    val useFahrenheit: Boolean = false,
    val invertCurrentSign: Boolean = false,
    val dualCellMode: Int = 0, // 0 = Auto-detect, 1 = Single-cell (1x), 2 = Dual-cell 2S (2x power)
    val themeMode: ThemeMode = ThemeMode.SUNSET,
    val uiStyle: UiStyle = UiStyle.LIQUID_GLASS,
    val widgetGlassStyle: Boolean = true,
    val monitoringEnabled: Boolean = false,
    val startOnBoot: Boolean = false,
    val chargeLimitAlertEnabled: Boolean = true,
    val chargeLimitPercent: Int = 80,
    val highTempAlertEnabled: Boolean = true,
    val highTempThresholdC: Int = 42,
    val lowBatteryAlertEnabled: Boolean = true,
    val lowBatteryThresholdPercent: Int = 20
)

data class PermissionChecklist(
    val notificationsGranted: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val writeSettingsGranted: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val batteryStatsGranted: Boolean = false,
    val dumpGranted: Boolean = false,
    val interactAcrossUsersGranted: Boolean = false,
    val shizukuStatusLabel: String = "Not checked",
    val shizukuGranted: Boolean = false
)

data class AppUsageEntry(
    val packageName: String,
    val label: String,
    val durationMs: Long
)

data class BatteryUiState(
    val snapshot: BatterySnapshot? = null,
    val health: HealthEstimate? = null,
    val samples: List<BatterySample> = emptyList(),
    val sessions: List<ChargeSession> = emptyList(),
    val healthHistory: List<HealthHistoryEntry> = emptyList(),
    val unplugStats: UnplugStats = UnplugStats(),
    val networkDataUsage: NetworkDataUsage = NetworkDataUsage(),
    val overnightSummary: OvernightDrainSummary? = null,
    val lastChargerTest: ChargerTestResult? = null,
    val careMetrics: CareMetrics = CareMetrics(),
    val dischargeTest: DischargeTestState = DischargeTestState(),
    val lifeTest: LifeTestState = LifeTestState(),
    val settings: AppSettings = AppSettings(),
    val sysfsEntries: List<SysfsEntry> = emptyList(),
    val dumpsysParsed: DumpsysParsed? = null,
    val estimatedPowerProfileMah: Double? = null,
    val usageAccessGranted: Boolean = false,
    val topBatteryApps: List<AppUsageEntry> = emptyList(),
    val permissions: PermissionChecklist = PermissionChecklist(),
    val developerOptionsEnabled: Boolean = false,
    val lastPairCode: String = "",
    val appCountedCycles: Double = 0.0,
    val activeNetworkLabel: String = "Offline",
    val lastCrashLog: String = ""
)
