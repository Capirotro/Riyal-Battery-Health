package com.riyal.batteryhealth.nativecore

import android.os.Build
import kotlin.math.abs

data class NativePowerResult(
    val currentNowMa: Double,
    val currentAvgMa: Double,
    val signedCurrentMa: Double,
    val powerWatts: Double,
    val rawPowerWatts: Double,
    val packVoltageVolts: Double,
    val unitIsMa: Boolean,
    val dualCellMultiplier: Double
)

object RustCore {

    val loaded: Boolean = runCatching {
        System.loadLibrary("riyal_core")
        true
    }.getOrDefault(false)

    private external fun nativeVersion(): String
    private external fun nativeResetFilter()
    private external fun nativeComputePower(
        rawCurrentNow: Long,
        hasCurrentNow: Boolean,
        rawCurrentAvg: Long,
        hasCurrentAvg: Boolean,
        voltageMv: Int,
        isCharging: Boolean,
        invertSign: Boolean,
        oemPrefersMa: Boolean,
        dualCellMode: Int,
        detectedDualCell: Boolean
    ): DoubleArray

    private external fun nativeEstimateChargeMinutes(
        currentLevel: Int,
        targetLevel: Int,
        fullCapMah: Double,
        chargeCurrentMa: Double
    ): Int

    private external fun nativeThermalRoomPercent(headroom: Float): Int
    private external fun nativeParseDumpsys(text: String): DoubleArray
    private external fun nativeDetectDualCell(
        levelDelta: Int,
        designCapacityMah: Double,
        integratedCurrentMah: Double,
        voltageMv: Int
    ): Int

    /** OEMs that report BATTERY_PROPERTY_CURRENT_NOW directly in mA (not µA). */
    val oemPrefersMa: Boolean by lazy {
        val m = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        m.contains("oneplus") || m.contains("oppo") || m.contains("realme") ||
            m.contains("oplus") || m.contains("vivo") || m.contains("iqoo") ||
            m.contains("cph2661") || m.contains("cph")
    }

    /** Known dual-cell (2S) fast-charge families reporting single-cell voltage (~3.8–4.4 V). */
    val knownDualCellHint: Boolean by lazy {
        val m = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        m.contains("cph2661") || // OnePlus Nord 4
            m.contains("nord 4") ||
            m.contains("oneplus 11") || m.contains("oneplus 12") || m.contains("oneplus 13") ||
            m.contains("cph2449") || m.contains("cph2581") || m.contains("cph2573") ||
            m.contains("pjd110") || m.contains("pje110")
    }

    fun version(): String = if (loaded) {
        runCatching { nativeVersion() }.getOrDefault("Rust Core 1.0")
    } else {
        "Kotlin Fallback"
    }

    fun resetFilter() {
        if (loaded) runCatching { nativeResetFilter() }
    }

    fun computePower(
        rawCurrentNow: Long?,
        rawCurrentAvg: Long?,
        voltageMv: Int,
        isCharging: Boolean,
        invertSign: Boolean,
        dualCellMode: Int,
        detectedDualCell: Boolean
    ): NativePowerResult {
        if (loaded) {
            val out = runCatching {
                nativeComputePower(
                    rawCurrentNow ?: 0L,
                    rawCurrentNow != null,
                    rawCurrentAvg ?: 0L,
                    rawCurrentAvg != null,
                    voltageMv,
                    isCharging,
                    invertSign,
                    oemPrefersMa,
                    dualCellMode,
                    detectedDualCell
                )
            }.getOrNull()
            if (out != null && out.size == 8) {
                return NativePowerResult(
                    currentNowMa = out[0],
                    currentAvgMa = out[1],
                    signedCurrentMa = out[2],
                    powerWatts = out[3],
                    rawPowerWatts = out[4],
                    packVoltageVolts = out[5],
                    unitIsMa = out[6] > 0.5,
                    dualCellMultiplier = out[7]
                )
            }
        }
        // Safe pure-Kotlin fallback matching the exact same physics
        val peak = maxOf(abs(rawCurrentNow ?: 0L), abs(rawCurrentAvg ?: 0L))
        val unitIsMa = if (peak > 35_000L) false else oemPrefersMa || peak in 1L..15_000L
        val scale = if (unitIsMa) 1.0 else 1000.0
        val magNow = (abs(rawCurrentNow ?: rawCurrentAvg ?: 0L)) / scale
        val magAvg = (abs(rawCurrentAvg ?: rawCurrentNow ?: 0L)) / scale
        val mult = if (voltageMv >= 6500) 1.0 else when (dualCellMode) {
            2 -> 2.0
            1 -> 1.0
            else -> if (detectedDualCell) 2.0 else 1.0
        }
        val packV = (voltageMv / 1000.0) * mult
        val watts = (magNow / 1000.0) * packV
        val signed = if (isCharging) magNow else -magNow
        return NativePowerResult(
            currentNowMa = magNow,
            currentAvgMa = magAvg,
            signedCurrentMa = if (invertSign) -signed else signed,
            powerWatts = watts,
            rawPowerWatts = watts,
            packVoltageVolts = packV,
            unitIsMa = unitIsMa,
            dualCellMultiplier = mult
        )
    }

    fun estimateChargeMinutes(
        currentLevel: Int,
        targetLevel: Int,
        fullCapMah: Double,
        chargeCurrentMa: Double
    ): Int? {
        if (loaded) {
            val mins = runCatching {
                nativeEstimateChargeMinutes(currentLevel, targetLevel, fullCapMah, chargeCurrentMa)
            }.getOrDefault(-1)
            return mins.takeIf { it >= 0 }
        }
        if (currentLevel >= targetLevel) return 0
        val ma = abs(chargeCurrentMa)
        if (ma < 80.0 || fullCapMah < 500.0) return null
        val needed = fullCapMah * ((targetLevel - currentLevel) / 100.0)
        val taper = if (targetLevel > 80) 1.18 else 1.04
        return ((needed / ma) * 60.0 * taper).toInt().coerceIn(1, 600)
    }

    fun thermalRoomPercent(headroom: Float): Int? {
        if (loaded) {
            val pct = runCatching { nativeThermalRoomPercent(headroom) }.getOrDefault(-1)
            return pct.takeIf { it >= 0 }
        }
        if (headroom.isNaN() || headroom <= 0f) return null
        return (((1.15f - headroom) / 0.65f) * 100f).toInt().coerceIn(0, 100)
    }

    fun detectDualCell(
        levelDelta: Int,
        designCapacityMah: Double,
        integratedCurrentMah: Double,
        voltageMv: Int
    ): Int {
        if (loaded) {
            return runCatching {
                nativeDetectDualCell(levelDelta, designCapacityMah, integratedCurrentMah, voltageMv)
            }.getOrDefault(-1)
        }
        if (voltageMv >= 6500) return 0
        if (levelDelta < 4 || designCapacityMah < 3500.0 || integratedCurrentMah < 20.0) return -1
        val expected = designCapacityMah * (levelDelta / 100.0)
        val ratio = expected / integratedCurrentMah
        return when {
            ratio in 1.55..2.8 -> 1
            ratio in 0.55..1.35 -> 0
            else -> -1
        }
    }

    fun parseDumpsysFast(text: String): DoubleArray? {
        if (!loaded) return null
        return runCatching { nativeParseDumpsys(text) }.getOrNull()
    }
}
