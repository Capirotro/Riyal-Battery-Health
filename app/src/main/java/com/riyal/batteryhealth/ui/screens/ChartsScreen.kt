package com.riyal.batteryhealth.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.data.ChargeSession
import com.riyal.batteryhealth.ui.components.CleanKvRow
import com.riyal.batteryhealth.ui.components.GlassCard
import com.riyal.batteryhealth.ui.components.PillBadge
import com.riyal.batteryhealth.ui.components.SectionHeader
import com.riyal.batteryhealth.ui.components.SleekProgressBar
import com.riyal.batteryhealth.ui.components.SparklineChart
import com.riyal.batteryhealth.ui.theme.RiyalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ChartsScreen(
    state: BatteryUiState,
    chargerTestRunning: Boolean,
    chargerTestRemainingSec: Int,
    onStartChargerTest: () -> Unit,
    onSetDualCellMode: (Int) -> Unit,
    onStartDischargeTest: () -> Unit,
    onResetDischargeTest: () -> Unit,
    onShareDischargeResult: () -> Unit,
    onStartLifeTest: (Int) -> Unit,
    onStopLifeTest: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    val samples = state.samples
    val settings = state.settings
    val snap = state.snapshot
    val health = state.health

    val fullMah = health?.estimatedFullCapacityMah ?: health?.designCapacityMah ?: 4500.0
    val estRemainingHrs = if (snap != null && !snap.isCharging && (snap.currentNowMa ?: 0.0) != 0.0) {
        val remMah = snap.chargeCounterMah ?: (fullMah * (snap.level / 100.0))
        val drawMa = abs(snap.currentAvgMa ?: snap.currentNowMa ?: 300.0).coerceAtLeast(50.0)
        remMah / drawMa
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Charging",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${samples.size} live readings • charger & life tests",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Upgraded 15s Charger Speed Test Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = RiyalColors.Orange, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Charger & Life Test", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        state.lastChargerTest?.let { t ->
                            val badgeColor = when {
                                t.ratingLabel.contains("Super Fast") || t.ratingLabel.contains("Fast") -> RiyalColors.Emerald
                                t.ratingLabel.contains("Standard") -> RiyalColors.Cyan
                                t.ratingLabel.contains("Trickle") -> RiyalColors.Coral
                                else -> RiyalColors.Amber
                            }
                            PillBadge(text = t.ratingLabel, color = badgeColor)
                        }
                    }

                    estRemainingHrs?.let { hrs ->
                        val h = hrs.toInt()
                        val m = ((hrs - h) * 60).toInt()
                        Text(
                            text = "Estimated remaining battery life: ${h}h ${m}m at current draw",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiyalColors.Emerald
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(visible = chargerTestRunning) {
                        val prog = ((15 - chargerTestRemainingSec) / 15f).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SleekProgressBar(progress = prog, color = RiyalColors.Orange, height = 7.dp)
                            Text(
                                text = "Measuring unsmoothed peak & cell current (${chargerTestRemainingSec}s left)…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    state.lastChargerTest?.let { t ->
                        CleanKvRow("Measured / Peak Power", "%.1f W / %.1f W".format(Locale.US, t.avgWatts, t.peakWatts), RiyalColors.OrangeGlow)
                        CleanKvRow("Cell Current (avg)", "%.0f mA".format(Locale.US, t.avgMa))
                        CleanKvRow("Cell Mode Used", if (t.dualCellMult > 1.5) "Dual-Cell 2S (×2 W)" else "Single-Cell 1S (×1 W)")
                        CleanKvRow("Voltage Range (Sag)", "${t.minVoltageMv}–${t.maxVoltageMv} mV (${t.maxVoltageMv - t.minVoltageMv} mV)")
                        CleanKvRow("Temp / Rise", "%.1f °C (%+.1f °C)".format(Locale.US, t.tempC, t.tempRiseC))
                        t.estToFullMinutes?.let { eta ->
                            CleanKvRow("Est. Time to 100%", "${eta / 60}h ${eta % 60}m", RiyalColors.Emerald)
                        }
                        if (t.note.isNotBlank()) {
                            Text(
                                text = t.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } ?: Text(
                        text = "Plug in your charger to measure unsmoothed cell power, peak wattage, voltage sag, temperature rise, and ETA. Note: fast chargers slow down above 75–80%, when warm, or with screen on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val is2S = (snap?.powerMultiplier ?: 1.0) > 1.5 || settings.dualCellMode == 2
                        androidx.compose.material3.FilterChip(
                            selected = settings.dualCellMode == 0,
                            onClick = { onSetDualCellMode(0) },
                            label = { Text("Auto") }
                        )
                        androidx.compose.material3.FilterChip(
                            selected = settings.dualCellMode == 1,
                            onClick = { onSetDualCellMode(1) },
                            label = { Text("1S") }
                        )
                        androidx.compose.material3.FilterChip(
                            selected = settings.dualCellMode == 2,
                            onClick = { onSetDualCellMode(2) },
                            label = { Text(if (is2S) "2S ✓" else "2S ×2") }
                        )
                    }

                    Button(
                        onClick = onStartChargerTest,
                        enabled = !chargerTestRunning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RiyalColors.Orange,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (chargerTestRunning) "Sampling Charger… ${chargerTestRemainingSec}s"
                            else "Run 15s Charger Speed Test"
                        )
                    }
                }
            }
        }

        item {
            ChartCard(
                icon = Icons.Rounded.Bolt,
                title = if ((snap?.powerMultiplier ?: 1.0) > 1.5) "Power Flow (2S Dual-Cell)" else "Power Flow",
                latest = samples.lastOrNull()?.let { "%.2f W".format(Locale.US, it.powerWatts) } ?: "—",
                accent = RiyalColors.OrangeGlow,
                values = samples.map { it.powerWatts.toFloat() },
                minFloor = 0f
            )
        }
        item {
            ChartCard(
                icon = Icons.AutoMirrored.Rounded.ShowChart,
                title = "Current",
                latest = samples.lastOrNull()?.let { "%.0f mA".format(Locale.US, abs(it.currentMa)) } ?: "—",
                accent = RiyalColors.EmeraldBright,
                values = samples.map { abs(it.currentMa).toFloat() },
                minFloor = 0f
            )
        }
        item {
            ChartCard(
                icon = Icons.Rounded.Thermostat,
                title = "Temperature",
                latest = samples.lastOrNull()?.let { BatteryReader.formatTemperature(it.temperatureC, settings.useFahrenheit) } ?: "—",
                accent = RiyalColors.Amber,
                values = samples.map { if (settings.useFahrenheit) it.temperatureC * 9f / 5f + 32f else it.temperatureC }
            )
        }
        item {
            ChartCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Cell Voltage",
                latest = samples.lastOrNull()?.let { "${it.voltageMv} mV" } ?: "—",
                accent = RiyalColors.Violet,
                values = samples.map { it.voltageMv.toFloat() }
            )
        }

        // Full Discharge Capacity Test Card (Pro feature — unlocked free!)
        item {
            val dt = state.dischargeTest
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = RiyalColors.Emerald, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Full Discharge Capacity Test", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        PillBadge(
                            text = when {
                                dt.completed -> "Done"
                                dt.active -> "Running"
                                else -> "Ready"
                            },
                            color = when {
                                dt.completed -> RiyalColors.Emerald
                                dt.active -> RiyalColors.Orange
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    when {
                        dt.completed && dt.resultFullCapMah != null -> {
                            CleanKvRow("Measured Capacity", "${dt.resultFullCapMah.toInt()} mAh", RiyalColors.Emerald)
                            CleanKvRow("Health Estimate", dt.resultHealthPct?.let { "%.1f%%".format(Locale.US, it) } ?: "—", RiyalColors.OrangeGlow)
                            CleanKvRow("Dropped Range", "${dt.startLevel}% → ${dt.lastLevel}% (${dt.dischargedMah.toInt()} mAh)")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onShareDischargeResult, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                                    Text("Share Result", color = Color.White)
                                }
                                androidx.compose.material3.OutlinedButton(onClick = onResetDischargeTest, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                                    Text("New Test")
                                }
                            }
                        }
                        dt.active -> {
                            val dropped = (dt.startLevel - dt.lastLevel).coerceAtLeast(0)
                            val prog = (dropped / 85f).coerceIn(0f, 1f)
                            SleekProgressBar(progress = prog, color = RiyalColors.Emerald, height = 7.dp)
                            CleanKvRow("Progress", "${dt.startLevel}% → ${dt.lastLevel}% (-$dropped%)")
                            CleanKvRow("Discharged So Far", "${dt.dischargedMah.toInt()} mAh")
                            dt.resultFullCapMah?.let {
                                CleanKvRow("Live Estimate", "${it.toInt()} mAh (%.1f%%)".format(Locale.US, dt.resultHealthPct ?: 0.0), RiyalColors.OrangeGlow)
                            }
                            Text(
                                text = "Use your phone normally down to ~15% without plugging in. Auto-completes & feeds your Overall Health.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            androidx.compose.material3.OutlinedButton(onClick = onResetDischargeTest, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Text("Cancel Test")
                            }
                        }
                        else -> {
                            Text(
                                text = "Charge to 100% (or ≥80%), unplug, and start this test. Measuring a full discharge gives one of the most accurate real capacity readings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onStartDischargeTest,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Emerald, contentColor = Color.Black)
                            ) {
                                Text("Start Discharge Test")
                            }
                        }
                    }
                }
            }
        }

        // Battery Life Test at Fixed Brightness Card
        item {
            val lt = state.lifeTest
            val context = androidx.compose.ui.platform.LocalContext.current
            val canWrite = android.provider.Settings.System.canWrite(context)
            val selectedBriState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(50) }
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Battery Life Test", style = MaterialTheme.typography.titleMedium)
                        PillBadge(
                            text = if (lt.active) "${lt.brightnessPercent}% fixed" else "Compare",
                            color = if (lt.active) RiyalColors.Cyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (lt.active) {
                        val elapsedMin = ((System.currentTimeMillis() - lt.startTimeMs) / 60_000L).coerceAtLeast(1L)
                        val dropped = (lt.startLevel - (snap?.level ?: lt.startLevel)).coerceAtLeast(0)
                        val projectedHrs = if (dropped >= 1) (100.0 / dropped) * (elapsedMin / 60.0) else null
                        CleanKvRow("Elapsed Time", "${elapsedMin / 60}h ${elapsedMin % 60}m")
                        CleanKvRow("Dropped", "${lt.startLevel}% → ${snap?.level ?: lt.startLevel}% (-$dropped%)")
                        CleanKvRow(
                            "Projected 100→0% Life",
                            projectedHrs?.let { "%.1f hours".format(Locale.US, it) } ?: "Waiting for 1% drop…",
                            RiyalColors.Cyan
                        )
                        androidx.compose.material3.OutlinedButton(
                            onClick = onStopLifeTest,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Stop & Restore Brightness") }
                    } else {
                        Text(
                            text = if (canWrite) {
                                "Locks screen brightness for fair comparisons across updates or phones. Brightness restores automatically when stopped."
                            } else {
                                "Choose brightness to start a timed battery life run (grant Modify System Settings for automatic brightness lock)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(25, 50, 75, 100).forEach { b ->
                                androidx.compose.material3.FilterChip(
                                    selected = selectedBriState.intValue == b,
                                    onClick = { selectedBriState.intValue = b },
                                    label = { Text("$b%") }
                                )
                            }
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onStartLifeTest(selectedBriState.intValue) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Start at ${selectedBriState.intValue}% Brightness") }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(title = "Charge History (${state.sessions.size})", modifier = Modifier.weight(1f))
                if (state.sessions.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (state.sessions.isEmpty()) {
            item {
                GlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No completed sessions yet", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Start Background Monitoring to log sessions, wattage, gained mAh, and apps used during each charge.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.sessions, key = { it.id }) { session ->
                SessionRowCard(
                    session = session,
                    useFahrenheit = settings.useFahrenheit,
                    onDelete = { onDeleteSession(session.id) }
                )
            }
        }
    }
}

@Composable
private fun ChartCard(
    icon: ImageVector,
    title: String,
    latest: String,
    accent: Color,
    values: List<Float>,
    minFloor: Float? = null
) {
    GlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall)
                }
                com.riyal.batteryhealth.ui.components.AnimatedMetricValue(
                    text = latest,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            SparklineChart(values = values, lineColor = accent, minFloor = minFloor)
            if (values.size >= 2) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Min %.1f".format(Locale.US, values.minOrNull() ?: 0f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Max %.1f".format(Locale.US, values.maxOrNull() ?: 0f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SessionRowCard(
    session: ChargeSession,
    useFahrenheit: Boolean,
    onDelete: () -> Unit
) {
    val formatter = androidx.compose.runtime.remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val dateLabel = androidx.compose.runtime.remember(session.startTimeMs) { formatter.format(Date(session.startTimeMs)) }
    val durationMin = ((session.endTimeMs - session.startTimeMs) / 60_000L).coerceAtLeast(1)

    GlassCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${session.startLevel}% → ${session.endLevel}%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = RiyalColors.OrangeGlow
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PillBadge(text = session.source, color = RiyalColors.Cyan)
                    androidx.compose.material3.IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete session",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text("$dateLabel • ${durationMin} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // DPI-safe 2x2 grid instead of cramped 4-item row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Peak %.1f W".format(Locale.US, session.peakWatts), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Avg %.1f W".format(Locale.US, session.avgWatts), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(session.gainedMah?.let { "+%.0f mAh".format(Locale.US, it) } ?: "— mAh", style = MaterialTheme.typography.labelMedium, color = RiyalColors.EmeraldBright, modifier = Modifier.weight(1f))
                Text("Peak ${BatteryReader.formatTemperature(session.peakTempC, useFahrenheit)}", style = MaterialTheme.typography.labelMedium, color = RiyalColors.Amber, modifier = Modifier.weight(1f))
            }
            if (session.topApps.isNotEmpty()) {
                Text(
                    text = "Apps: ${session.topApps.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
