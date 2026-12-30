package com.riyal.batteryhealth.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.data.BatteryReader
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.ui.components.CleanKvRow
import com.riyal.batteryhealth.ui.components.GlassCard
import com.riyal.batteryhealth.ui.components.PillBadge
import com.riyal.batteryhealth.ui.components.SectionHeader
import com.riyal.batteryhealth.ui.theme.RiyalColors
import java.util.Locale
import kotlin.math.abs

private const val ADB_DUMPSYS_CMD = "adb shell dumpsys battery"

@Composable
fun InfoScreen(
    state: BatteryUiState,
    initialDumpsysText: String,
    onRequestShizuku: () -> Unit,
    onReadViaShizuku: () -> Unit,
    onGrantPermsViaShizuku: () -> Unit,
    onStartWirelessPairing: () -> Unit,
    onOpenPermissionsDialog: () -> Unit,
    onParseDumpsys: (String) -> Unit,
    onClearCrashLog: () -> Unit
) {
    val context = LocalContext.current
    val perms = state.permissions
    val snap = state.snapshot
    val health = state.health
    val settings = state.settings
    var dumpsysInput by remember(initialDumpsysText) { mutableStateOf(initialDumpsysText) }
    val grantCmd = "adb shell pm grant ${context.packageName} android.permission.DUMP && adb shell pm grant ${context.packageName} android.permission.BATTERY_STATS"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Battery Info",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onOpenPermissionsDialog, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Perms", maxLines = 1)
                }
            }
        }

        // Complete Battery Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Battery", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Hardware readings reported directly by Android. Health Flag is the OS pass/fail check.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    CleanKvRow("Level", snap?.let { "${it.level}%" } ?: "—")
                    CleanKvRow("Status", snap?.statusText ?: "—")
                    CleanKvRow("Health Flag", snap?.healthText ?: "—", if (snap?.healthText == "Good") RiyalColors.EmeraldBright else RiyalColors.Amber)
                    CleanKvRow("Technology", snap?.technology ?: "Unknown")
                    CleanKvRow("Charge Counter", snap?.chargeCounterMah?.let { "%.0f mAh".format(Locale.US, it) } ?: "N/A")
                    CleanKvRow("Original Capacity", "${health?.designCapacityMah?.toInt() ?: settings.designCapacityMah} mAh")
                    CleanKvRow("Estimated Full Capacity", health?.estimatedFullCapacityMah?.let { "${it.toInt()} mAh" } ?: "Collecting", RiyalColors.OrangeGlow)
                    CleanKvRow("Cycles (Reported By Phone)", health?.cycleCount?.toString() ?: "Not exposed")
                    CleanKvRow(
                        "Cycles (Counted By App)",
                        if (state.appCountedCycles > 0.0) "%.2f".format(Locale.US, state.appCountedCycles) else "No Charges Yet"
                    )
                    Text(
                        text = "One cycle = 100% total charged (e.g. two 50% charges = 1 cycle).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CleanKvRow("Voltage", snap?.let { "%.3f V (pack %.2f V)".format(Locale.US, it.voltageVolts, it.packVoltageVolts) } ?: "—")
                    CleanKvRow("Temperature", snap?.let { BatteryReader.formatTemperature(it.temperatureC, settings.useFahrenheit) } ?: "—")
                    CleanKvRow("Current", snap?.signedCurrentMa?.let { val sg = if (it >= 0) "+" else "-"; "$sg%.0f mA (${snap.currentUnitLabel})".format(Locale.US, abs(it)) } ?: "—")
                    CleanKvRow("Raw Current Value", snap?.rawCurrentNow?.toString() ?: "—", mono = true)
                    CleanKvRow("Power Flow", snap?.powerWatts?.let { "%.2f W (×${snap.powerMultiplier.toInt()})".format(Locale.US, it) } ?: "—", RiyalColors.OrangeGlow)
                    CleanKvRow("Battery Type", snap?.batteryTypeHint ?: "Not Checked Yet")
                    CleanKvRow("Power Source", snap?.pluggedText ?: "—")
                    CleanKvRow("Calculation Engine", com.riyal.batteryhealth.nativecore.RustCore.version(), RiyalColors.Emerald)
                    snap?.chargingStatusText?.let { CleanKvRow("Charging Policy", it) }
                }
            }
        }

        // Phone Temperature Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Phone Temperature", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Above ~40 °C most phones throttle to cool down. \"Before It Slows Down\" shows thermal headroom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CleanKvRow("Battery", snap?.let { BatteryReader.formatTemperature(it.temperatureC, settings.useFahrenheit) } ?: "—")
                    CleanKvRow("Processor (CPU)", snap?.cpuTempC?.let { BatteryReader.formatTemperature(it, settings.useFahrenheit) } ?: "Not readable")
                    CleanKvRow("Phone Heat Level", snap?.heatLevelText ?: "Normal", if (snap?.heatLevelText == "Normal") RiyalColors.EmeraldBright else RiyalColors.Amber)
                    CleanKvRow("Before It Slows Down", snap?.thermalRoomPercent?.let { "$it%" } ?: "Unavailable", RiyalColors.Cyan)
                }
            }
        }

        // Phone Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Phone", style = MaterialTheme.typography.titleMedium)
                    CleanKvRow("Name", "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}")
                    CleanKvRow("Model", Build.MODEL)
                    CleanKvRow("Android", Build.VERSION.RELEASE)
                    CleanKvRow("SDK Version", Build.VERSION.SDK_INT.toString())
                    CleanKvRow("Security Patch", Build.VERSION.SECURITY_PATCH)
                    CleanKvRow("Build", Build.DISPLAY, mono = true)
                }
            }
        }

        // Shizuku Card
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = RiyalColors.EmeraldBright, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shizuku Direct Access", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        PillBadge(
                            text = if (perms.shizukuGranted) "Ready" else "Setup",
                            color = if (perms.shizukuGranted) RiyalColors.EmeraldBright else RiyalColors.Amber
                        )
                    }
                    Text(
                        text = "Status: ${perms.shizukuStatusLabel}. Auto-reads dumpsys battery for cycle count & OEM health (ASOC).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (perms.shizukuGranted) {
                            Button(
                                onClick = onReadViaShizuku,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Orange, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) { Text("Read Data", maxLines = 1) }
                            OutlinedButton(onClick = onGrantPermsViaShizuku, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                                Text("Grant Perms", maxLines = 1)
                            }
                        } else {
                            Button(
                                onClick = onRequestShizuku,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Orange, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Request Shizuku Access") }
                        }
                    }
                }
            }
        }

        // Wireless ADB Pairing Helper
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = RiyalColors.Cyan, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Wireless ADB Pairing", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        PillBadge(
                            text = if (state.developerOptionsEnabled) "Dev On" else "Dev Off",
                            color = if (state.developerOptionsEnabled) RiyalColors.EmeraldBright else RiyalColors.Amber
                        )
                    }
                    if (!state.developerOptionsEnabled) {
                        Text(
                            text = "Developer Options is currently turned off. Tap Pair Prompt for guided setup (About Phone → Build Number ×7).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.lastPairCode.isNotBlank()) {
                        Text("Captured code: ${state.lastPairCode}", style = MaterialTheme.typography.labelMedium, color = RiyalColors.EmeraldBright)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onStartWirelessPairing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Orange, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("Pair Prompt", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                if (state.developerOptionsEnabled) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                        .onFailure { Toast.makeText(context, "Could not open Developer Options", Toast.LENGTH_SHORT).show() }
                                } else {
                                    val opened = runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }.isSuccess
                                    if (!opened) runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                    Toast.makeText(context, "Tap Build Number 7 times to enable Developer Options", Toast.LENGTH_LONG).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (state.developerOptionsEnabled) "Dev Options" else "Enable Dev", maxLines = 1) }
                    }
                    CopyCommandRow("Grant DUMP & BATTERY_STATS:", grantCmd, context)
                }
            }
        }

        // Manual dumpsys Parser
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = RiyalColors.Amber, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Manual dumpsys Parser", style = MaterialTheme.typography.titleMedium)
                    }
                    CopyCommandRow("Run via ADB:", ADB_DUMPSYS_CMD, context)
                    OutlinedTextField(
                        value = dumpsysInput,
                        onValueChange = { dumpsysInput = it },
                        label = { Text("Paste dumpsys battery output") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onParseDumpsys(dumpsysInput) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Orange, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("Parse & Apply", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val text = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (text.isNotBlank()) {
                                    dumpsysInput = text
                                    onParseDumpsys(text)
                                } else Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Paste", maxLines = 1) }
                    }
                    state.dumpsysParsed?.let { parsed ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CleanKvRow("Cycle Count", parsed.cycleCount?.toString() ?: "Not found")
                        CleanKvRow("OEM Health (ASOC)", parsed.savedAsocPercent?.let { "$it%" } ?: "Not found")
                        CleanKvRow("Full Capacity", parsed.savedFullCapMah?.let { "${it.toInt()} mAh" } ?: "Not found")
                        CleanKvRow("Design Capacity", parsed.savedDesignCapMah?.let { "${it.toInt()} mAh" } ?: "Not found")
                        parsed.firstUseDate?.let { CleanKvRow("First Use", it) }
                        parsed.manufactureDate?.let { CleanKvRow("Manufactured", it) }
                        parsed.notes.forEach { n ->
                            Text("• $n", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Permission Status
        item { SectionHeader(title = "Permission Status") }
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CleanKvRow("Notifications", if (perms.notificationsGranted) "Granted" else "Denied")
                    CleanKvRow("Usage Access", if (perms.usageAccessGranted) "Granted" else "Not granted")
                    CleanKvRow("Modify Settings", if (perms.writeSettingsGranted) "Granted" else "Not granted")
                    CleanKvRow("Unrestricted Battery", if (perms.ignoringBatteryOptimizations) "Allowed" else "Restricted")
                    CleanKvRow("BATTERY_STATS", if (perms.batteryStatsGranted) "Granted" else "ADB / Shizuku")
                    CleanKvRow("DUMP", if (perms.dumpGranted) "Granted" else "ADB / Shizuku")
                    CleanKvRow("Shizuku API", perms.shizukuStatusLabel)
                }
            }
        }

        // Kernel sysfs probe
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DeveloperBoard, contentDescription = null, tint = RiyalColors.EmeraldBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kernel sysfs Probe", style = MaterialTheme.typography.titleSmall)
                    }
                    if (state.sysfsEntries.isEmpty()) {
                        Text(
                            text = "No /sys/class/power_supply nodes readable without elevated access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.sysfsEntries.forEach { entry ->
                            CleanKvRow(entry.path.substringAfterLast('/'), entry.value, mono = true)
                        }
                    }
                }
            }
        }

        // Local Last Crash Log (only visible if an uncaught exception occurred)
        if (state.lastCrashLog.isNotBlank()) {
            item {
                GlassCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Last Crash Log (Offline)", style = MaterialTheme.typography.titleSmall, color = RiyalColors.Coral)
                        Text(
                            text = state.lastCrashLog.take(1200),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("Crash Log", state.lastCrashLog))
                                    Toast.makeText(context, "Crash log copied", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Copy Trace") }
                            OutlinedButton(
                                onClick = onClearCrashLog,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Clear") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyCommandRow(label: String, command: String, context: Context) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = command,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = RiyalColors.EmeraldBright,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Command", command))
                Toast.makeText(context, "Copied command", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = RiyalColors.OrangeGlow, modifier = Modifier.size(18.dp))
            }
        }
    }
}
