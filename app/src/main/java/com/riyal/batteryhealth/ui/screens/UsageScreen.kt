package com.riyal.batteryhealth.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.ui.components.CleanKvRow
import com.riyal.batteryhealth.ui.components.GlassCard
import com.riyal.batteryhealth.ui.components.PillBadge
import com.riyal.batteryhealth.ui.components.SectionHeader
import com.riyal.batteryhealth.ui.components.SleekProgressBar
import com.riyal.batteryhealth.ui.components.StatTile
import com.riyal.batteryhealth.ui.theme.RiyalColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private object AppIconCache {
    private val cache = LruCache<String, Bitmap>(32)
    fun get(pkg: String): Bitmap? = cache.get(pkg)
    fun put(pkg: String, bmp: Bitmap) { cache.put(pkg, bmp) }
}

private fun fmtDuration(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

@Composable
fun UsageScreen(
    state: BatteryUiState,
    onRefreshUsage: () -> Unit,
    onRefreshWidgets: () -> Unit
) {
    val context = LocalContext.current
    val totalMs = state.topBatteryApps.sumOf { it.durationMs }.coerceAtLeast(0L)
    val u = state.unplugStats
    val data24 = state.networkDataUsage
    val elapsedMs = if (u.unpluggedAtMs > 0) (System.currentTimeMillis() - u.unpluggedAtMs).coerceAtLeast(0L) else 0L
    val curLevel = state.snapshot?.level ?: 0
    val drainPct = (u.unpluggedLevel - curLevel).coerceAtLeast(0)
    val drainRate = if (elapsedMs >= 60_000L && drainPct > 0) drainPct / (elapsedMs / 3_600_000.0)
    else if (state.snapshot != null && !state.snapshot.isCharging && (state.snapshot.currentAvgMa ?: 0.0) > 0.0) {
        val capMah = state.health?.estimatedFullCapacityMah ?: state.health?.designCapacityMah ?: 4500.0
        ((state.snapshot.currentAvgMa ?: 0.0) / capMah) * 100.0
    } else null

    val onRate = if (u.screenOnMs >= 60_000L && u.screenOnDrainPct > 0) {
        u.screenOnDrainPct / (u.screenOnMs / 3_600_000.0)
    } else null
    val offRate = if (u.screenOffMs >= 60_000L && u.screenOffDrainPct > 0) {
        u.screenOffDrainPct / (u.screenOffMs / 3_600_000.0)
    } else null
    val avgSotPerFullMs = if (u.screenOnMs >= 5L * 60_000L && u.screenOnDrainPct >= 3) {
        (u.screenOnMs.toDouble() * (100.0 / u.screenOnDrainPct.toDouble())).toLong().coerceAtMost(24L * 3_600_000L)
    } else null
    val deepSleepPct = if (u.screenOffMs >= 60_000L) {
        ((u.deepSleepMs.toDouble() / u.screenOffMs.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    } else 0

    val displaySotMs = if (u.screenOnMs >= 60_000L) u.screenOnMs else totalMs
    val sotLabel = if (u.screenOnMs >= 60_000L) "Screen-On" else if (totalMs > 0L) "Screen (24h)" else "Screen-On"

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

    // Prefer exact 24h NetworkStatsManager data when Usage Access is granted; fallback to since-unplug TrafficStats
    val showWifiBytes = if (data24.hasExact24h && data24.wifiBytes24h >= u.wifiDataBytes) data24.wifiBytes24h else u.wifiDataBytes
    val showMobileBytes = if (data24.hasExact24h && data24.mobileBytes24h >= u.mobileDataBytes) data24.mobileBytes24h else u.mobileDataBytes
    val showTotalBytes = (showWifiBytes + showMobileBytes).coerceAtLeast(0L)
    val dataRangeLabel = if (data24.hasExact24h) "Last 24h" else "Since unplug"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header with live non-truncating Wi-Fi / Mobile Data indicator
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Usage",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Text(
                        text = "Screen on/off, network & data used",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PillBadge(
                    text = state.activeNetworkLabel,
                    color = netColor,
                    leadingIcon = netIcon
                )
            }
        }

        // Since Last Unplug (Screen On / Off + Overall Drain)
        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Since Last Unplug",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (u.unpluggedAtMs > 0) fmtDuration(elapsedMs) else "Tracking",
                            style = MaterialTheme.typography.labelMedium,
                            color = RiyalColors.Orange
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sotLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(fmtDuration(displaySotMs), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = RiyalColors.Emerald)
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Drain", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (state.snapshot?.isCharging == true && drainPct == 0) "Chg" else "-$drainPct%",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = RiyalColors.Amber
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = drainRate?.let { "%.1f%%/hr".format(Locale.US, it) } ?: "0.0%/hr",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = RiyalColors.Orange
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Screen On vs Screen Off Drain Rate Split
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Screen-On Drain", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${fmtDuration(u.screenOnMs)} • -${u.screenOnDrainPct}%",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = onRate?.let { "%.1f%%/hr".format(Locale.US, it) } ?: "Measuring",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiyalColors.Emerald
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Screen-Off Drain", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${fmtDuration(u.screenOffMs)} • -${u.screenOffDrainPct}%",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = offRate?.let { "%.2f%%/hr".format(Locale.US, it) } ?: "Measuring",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiyalColors.Cyan
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Deep Sleep", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${fmtDuration(u.deepSleepMs)} ($deepSleepPct% of off)",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RiyalColors.Violet
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Avg SOT / 100%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = avgSotPerFullMs?.let { fmtDuration(it) } ?: "Collecting",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RiyalColors.Emerald
                            )
                        }
                    }
                }
            }
        }

        // Network Breakdown: Screen On & Screen Off for Wi-Fi and Mobile Data
        item {
            SectionHeader(title = "Wi-Fi & Mobile (Screen On / Off)", trailing = "Since unplug")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        icon = Icons.Rounded.Wifi,
                        label = "On • Wi-Fi",
                        value = fmtDuration(u.screenOnWifiMs),
                        hint = "Total: ${fmtDuration(u.wifiMs)}",
                        accent = RiyalColors.Emerald,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.NetworkCell,
                        label = "On • Mobile",
                        value = fmtDuration(u.screenOnMobileMs),
                        hint = "Total: ${fmtDuration(u.mobileDataMs)}",
                        accent = RiyalColors.Orange,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        icon = Icons.Rounded.Wifi,
                        label = "Off • Wi-Fi",
                        value = fmtDuration(u.screenOffWifiMs),
                        hint = "Standby Wi-Fi",
                        accent = RiyalColors.Cyan,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.NetworkCell,
                        label = "Off • Mobile",
                        value = fmtDuration(u.screenOffMobileMs),
                        hint = "Standby cellular",
                        accent = RiyalColors.Amber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Data Usage Card (Wi-Fi & Mobile Bytes Used)
        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.DataUsage, contentDescription = null, tint = RiyalColors.Cyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Data Used", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        PillBadge(text = dataRangeLabel, color = RiyalColors.Cyan)
                    }
                    CleanKvRow("Wi-Fi Data", BatteryReader.formatBytes(showWifiBytes), RiyalColors.Emerald)
                    CleanKvRow("Mobile Data", BatteryReader.formatBytes(showMobileBytes), RiyalColors.Orange)
                    CleanKvRow("Total Transferred", BatteryReader.formatBytes(showTotalBytes))
                    if (showTotalBytes > 0L) {
                        val wifiShare = (showWifiBytes.toFloat() / showTotalBytes.toFloat()).coerceIn(0f, 1f)
                        SleekProgressBar(progress = wifiShare, color = RiyalColors.Emerald, height = 6.dp)
                        Text(
                            text = "${(wifiShare * 100).toInt()}% Wi-Fi • ${100 - (wifiShare * 100).toInt()}% Mobile Data",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!data24.hasExact24h) {
                        Text(
                            text = "Grant Usage Access for exact 24-hour Wi-Fi & Mobile byte totals. Currently counting live since last unplug.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (u.wifiDataBytes > 0L || u.mobileDataBytes > 0L) {
                        Text(
                            text = "Since unplug: Wi-Fi ${BatteryReader.formatBytes(u.wifiDataBytes)} • Mobile ${BatteryReader.formatBytes(u.mobileDataBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Overnight / Idle Drain Summary (shows live idle drain too once unplugged >= 2h!)
        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = RiyalColors.Violet, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Overnight & Idle Drain", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    val ov = state.overnightSummary
                    if (ov != null) {
                        val h = ov.durationMinutes / 60
                        val m = ov.durationMinutes % 60
                        Text(
                            text = "${ov.startLevel}% → ${ov.endLevel}% (-${ov.dropPercent}%) in ${h}h ${m}m",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (ov.ratePerHour <= 1.2) RiyalColors.Emerald else RiyalColors.Amber
                        )
                        Text(
                            text = "Saved overnight drain rate: %.2f%%/hr".format(Locale.US, ov.ratePerHour),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (u.screenOffMs >= 30L * 60_000L) {
                        val idleMin = u.screenOffMs / 60_000L
                        val idleRate = offRate ?: 0.0
                        Text(
                            text = "Live screen-off: -${u.screenOffDrainPct}% over ${idleMin / 60}h ${idleMin % 60}m",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (idleRate <= 1.2) RiyalColors.Emerald else RiyalColors.Amber
                        )
                        Text(
                            text = "Idle drain rate: %.2f%%/hr (plug in after 3h+ to save morning summary)".format(Locale.US, idleRate),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Leave unplugged overnight with Background Monitor enabled to record morning idle drain per hour.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Foreground Apps Breakdown
        if (!state.usageAccessGranted) {
            item {
                GlassCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = RiyalColors.Orange, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("App Usage Breakdown", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(
                            text = "Grant Usage Access to display real app names, icons, screen time (24h), and exact Wi-Fi / Mobile data usage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Grant Access", color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) } },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("System")
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(title = "Top Apps (24h)", modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onRefreshUsage,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (state.topBatteryApps.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "No foreground app activity recorded in the last 24 hours.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                item {
                    GlassCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            state.topBatteryApps.forEachIndexed { index, entry ->
                                val share = if (totalMs > 0L) (entry.durationMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
                                val barColor = when (index) {
                                    0 -> RiyalColors.Orange
                                    1 -> RiyalColors.Emerald
                                    2 -> RiyalColors.Amber
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                AppUsageRow(
                                    packageName = entry.packageName,
                                    label = entry.label,
                                    durationText = fmtDuration(entry.durationMs),
                                    percent = (share * 100).toInt(),
                                    progress = share,
                                    barColor = barColor
                                )
                                if (index < state.topBatteryApps.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Home-screen Widgets Sync Card
        item {
            GlassCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Widgets, contentDescription = null, tint = RiyalColors.Orange, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Home-Screen Widgets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(
                        text = "6 widgets included: Health, Temp, Power, Voltage, Status Strip & Active Apps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRefreshWidgets,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Sync All 6 Widgets")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUsageRow(
    packageName: String,
    label: String,
    durationText: String,
    percent: Int,
    progress: Float,
    barColor: Color
) {
    val context = LocalContext.current
    var iconBitmap by remember(packageName) {
        mutableStateOf<ImageBitmap?>(AppIconCache.get(packageName)?.asImageBitmap())
    }
    LaunchedEffect(packageName) {
        if (iconBitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val drawable = context.packageManager.getApplicationIcon(packageName)
                    drawable.toBitmap(width = 96, height = 96).also { AppIconCache.put(packageName, it) }
                }.getOrNull()
            }
            if (loaded != null) iconBitmap = loaded.asImageBitmap()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bmp = iconBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = label,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "$durationText  $percent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            SleekProgressBar(progress = progress, color = barColor, height = 5.dp)
        }
    }
}
