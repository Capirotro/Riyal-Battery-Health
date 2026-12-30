package com.riyal.batteryhealth.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.ui.components.BatteryHeroGauge
import com.riyal.batteryhealth.ui.components.GlassCard
import com.riyal.batteryhealth.ui.components.PillBadge
import com.riyal.batteryhealth.ui.components.SectionHeader
import com.riyal.batteryhealth.ui.components.SleekProgressBar
import com.riyal.batteryhealth.ui.components.SparklineChart
import com.riyal.batteryhealth.ui.components.StatTile
import com.riyal.batteryhealth.ui.theme.RiyalColors
import java.util.Locale
import kotlin.math.abs

@Composable
fun OverviewScreen(
    state: BatteryUiState,
    onToggleMonitoring: (Boolean) -> Unit,
    onShareReport: () -> Unit,
    onShareImage: () -> Unit,
    onOpenSettingsHealthPrompt: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val snap = state.snapshot
    val health = state.health
    val settings = state.settings
    val care = state.careMetrics

    val level = snap?.level ?: 0
    val isCharging = snap?.isCharging == true
    val tempC = snap?.temperatureC ?: 0f

    val accentStart = when {
        tempC >= settings.highTempThresholdC -> RiyalColors.Coral
        level <= settings.lowBatteryThresholdPercent && !isCharging -> RiyalColors.Amber
        isCharging -> RiyalColors.Orange
        else -> RiyalColors.Emerald
    }
    val accentEnd = if (isCharging) RiyalColors.Cyan else RiyalColors.Emerald

    val netIcon = when (state.activeNetworkLabel) {
        "Wi-Fi" -> Icons.Rounded.Wifi
        "Mobile Data" -> Icons.Rounded.NetworkCell
        else -> Icons.Rounded.SignalWifiOff
    }
    val netColor = when (state.activeNetworkLabel) {
        "Wi-Fi" -> RiyalColors.Emerald
        "Mobile Data" -> RiyalColors.Orange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val fullMah = health?.estimatedFullCapacityMah ?: health?.designCapacityMah ?: settings.designCapacityMah.toDouble()
    val limitTarget = settings.chargeLimitPercent.coerceIn(50, 99)
    val etaToLimit = if (isCharging && level < limitTarget) BatteryReader.estimateChargeMinutes(level, limitTarget, fullMah, snap?.currentNowMa) else null
    val etaTo100 = if (isCharging && level < 100) BatteryReader.estimateChargeMinutes(level, 100, fullMah, snap?.currentNowMa) else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimal Apple/Pixel header with live Wi-Fi / Mobile Data indicator
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "Health",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Text(
                        text = "Riyal Battery",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                PillBadge(
                    text = state.activeNetworkLabel,
                    color = netColor,
                    leadingIcon = netIcon
                )
                Spacer(modifier = Modifier.width(6.dp))
                FilledTonalIconButton(
                    onClick = onShareImage,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share Health Card Image", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Precision Hero Card
        item {
            GlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PillBadge(
                            text = snap?.healthText ?: "Reading",
                            color = if (snap?.healthText == "Good") RiyalColors.EmeraldBright else RiyalColors.Amber
                        )
                        PillBadge(
                            text = if (settings.monitoringEnabled) "Monitoring" else "Live",
                            color = if (settings.monitoringEnabled) RiyalColors.OrangeGlow else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    BatteryHeroGauge(
                        percent = level,
                        statusLabel = snap?.statusText ?: "Scanning",
                        subtitle = snap?.pluggedText ?: "—",
                        accentStart = accentStart,
                        accentEnd = accentEnd,
                        isCharging = isCharging
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live Power Strip (Rust EMA smoothed + animated)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.ElectricBolt,
                                contentDescription = null,
                                tint = accentStart,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isCharging) "Charging Power" else "Discharge Draw",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (isCharging || settings.monitoringEnabled) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        com.riyal.batteryhealth.ui.components.PulsingLiveDot(
                                            color = accentStart,
                                            active = true
                                        )
                                    }
                                }
                                com.riyal.batteryhealth.ui.components.AnimatedMetricValue(
                                    text = snap?.powerWatts?.let {
                                        val multNote = if ((snap.powerMultiplier) > 1.5) " (2S)" else ""
                                        "%.2f W$multNote".format(Locale.US, it)
                                    } ?: "—",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            com.riyal.batteryhealth.ui.components.AnimatedMetricValue(
                                text = snap?.signedCurrentMa?.let {
                                    val sign = if (it >= 0) "+" else "-"
                                    "$sign%.0f mA".format(Locale.US, abs(it))
                                } ?: "— mA",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = accentStart
                            )
                            if (etaTo100 != null) {
                                val etaText = if (etaToLimit != null) "~${etaToLimit}m to $limitTarget% • ${etaTo100}m full" else "~${etaTo100}m to full"
                                Text(
                                    text = etaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Real vs Settings Health Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = null,
                                tint = RiyalColors.OrangeGlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Real vs Settings Health",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val hp = health?.healthPercent
                        PillBadge(
                            text = BatteryReader.wearGrade(hp),
                            color = when {
                                hp == null -> RiyalColors.Amber
                                hp >= 85.0 -> RiyalColors.EmeraldBright
                                hp >= 75.0 -> RiyalColors.Amber
                                else -> RiyalColors.Coral
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val hp = health?.healthPercent
                    val settingsHp = health?.settingsReportedHealthPercent

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("REAL MEASURED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = hp?.let { "%.1f%%".format(Locale.US, it) } ?: "—",
                                style = MaterialTheme.typography.headlineLarge,
                                color = if (hp != null && hp >= 80.0) RiyalColors.EmeraldBright else RiyalColors.OrangeGlow,
                                maxLines = 1
                            )
                            SleekProgressBar(
                                progress = ((hp ?: 0.0) / 100.0).toFloat(),
                                color = RiyalColors.Emerald,
                                height = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .padding(top = 6.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text("FROM SETTINGS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = settingsHp?.let { "$it%" } ?: "Not set",
                                style = MaterialTheme.typography.headlineLarge,
                                color = if (settingsHp != null) RiyalColors.OrangeGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            SleekProgressBar(
                                progress = ((settingsHp ?: 0) / 100f),
                                color = RiyalColors.Orange,
                                height = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .padding(top = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    val est = health?.estimatedFullCapacityMah?.let { "${it.toInt()}" } ?: "—"
                    val des = health?.designCapacityMah?.toInt() ?: settings.designCapacityMah
                    val diffText = if (hp != null && settingsHp != null) {
                        val d = hp - settingsHp
                        val s = if (d >= 0) "+" else ""
                        "Diff $s%.1f%%".format(Locale.US, d)
                    } else {
                        "Wear ${health?.wearPercent?.let { "%.1f%%".format(Locale.US, it) } ?: "—"}"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("$est / $des mAh", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(diffText, style = MaterialTheme.typography.labelMedium, color = RiyalColors.OrangeGlow)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("OS Cycles: ${health?.cycleCount?.toString() ?: "—"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("App Cycles: %.2f".format(Locale.US, state.appCountedCycles), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!health?.combinedNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${health?.confidenceLabel ?: "Collecting"} confidence • ${health?.combinedNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenSettingsHealthPrompt,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = if (settingsHp != null) "Edit ($settingsHp%)" else "Set Settings %",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onShareReport,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Share Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Battery Care Score Card (tracks daily time plugged at 100%, heat & deep discharge)
        item {
            val careColor = when {
                care.score >= 90 -> RiyalColors.EmeraldBright
                care.score >= 75 -> RiyalColors.Cyan
                care.score >= 55 -> RiyalColors.Amber
                else -> RiyalColors.Coral
            }
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = careColor, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Battery Care Score", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        PillBadge(text = "${care.score}/100 • ${care.grade}", color = careColor)
                    }
                    SleekProgressBar(progress = care.score / 100f, color = careColor, height = 6.dp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "At 100% plugged: ${care.timeAt100TodayMs / 60_000L}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Warm ≥38°C: ${care.highTempTodayMs / 60_000L}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Deep discharges (≤15%) today: ${care.deepDischargeToday}. Unplugging near ${settings.chargeLimitPercent}% & staying cool keeps your score near 100.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Live Telemetry 2x3 Grid
        item {
            SectionHeader(title = "Live Telemetry", trailing = "2s refresh")
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        icon = Icons.Rounded.Thermostat,
                        label = "Battery",
                        value = snap?.let { BatteryReader.formatTemperature(it.temperatureC, settings.useFahrenheit) } ?: "—",
                        hint = snap?.heatLevelText ?: "Normal",
                        accent = if (tempC >= settings.highTempThresholdC) RiyalColors.Coral else RiyalColors.Amber,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.Bolt,
                        label = "Voltage",
                        value = snap?.let { "%.3f V".format(Locale.US, it.voltageVolts) } ?: "—",
                        hint = snap?.let { "${it.voltageMv} mV" } ?: "—",
                        accent = RiyalColors.Cyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        icon = Icons.Rounded.Speed,
                        label = "Avg Current",
                        value = snap?.currentAvgMa?.let { "%.0f mA".format(Locale.US, abs(it)) } ?: "—",
                        hint = "Hardware avg",
                        accent = RiyalColors.EmeraldBright,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.Memory,
                        label = "Stored",
                        value = snap?.chargeCounterMah?.let { "%.0f mAh".format(Locale.US, it) } ?: "N/A",
                        hint = "Charge counter",
                        accent = RiyalColors.Violet,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        icon = Icons.Rounded.Power,
                        label = "Source",
                        value = snap?.pluggedText ?: "—",
                        hint = snap?.chargingStatusText ?: "Standard",
                        accent = RiyalColors.OrangeGlow,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.Science,
                        label = "Chemistry",
                        value = snap?.technology ?: "Unknown",
                        hint = snap?.batteryTypeHint ?: "—",
                        accent = RiyalColors.EmeraldBright,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Health History Trend
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = RiyalColors.EmeraldBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Health Trend", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("${state.healthHistory.size} logs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.healthHistory.size >= 2) {
                        SparklineChart(
                            values = state.healthHistory.map { it.healthPercent.toFloat() },
                            lineColor = RiyalColors.EmeraldBright,
                            minFloor = 60f
                        )
                    } else {
                        Text(
                            text = "Riyal saves a dated health reading every 6 hours to plot long-term battery wear.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Monitoring Control Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = RiyalColors.OrangeGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Background Monitor", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (settings.monitoringEnabled) {
                            "Active • Logging SOT, Wi-Fi/Data, overnight drain & alerts (${settings.chargeLimitPercent}% / ${settings.highTempThresholdC}°C)."
                        } else {
                            "Start monitoring for live alerts, overnight drain reports, charge history & auto-updating widgets."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onToggleMonitoring(!settings.monitoringEnabled) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (settings.monitoringEnabled) MaterialTheme.colorScheme.surfaceContainerHigh else RiyalColors.Orange,
                                contentColor = if (settings.monitoringEnabled) MaterialTheme.colorScheme.onSurface else Color.White
                            )
                        ) {
                            Text(if (settings.monitoringEnabled) "Stop" else "Start Monitor", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Battery Info", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
