package com.riyal.batteryhealth.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.data.AppSettings
import com.riyal.batteryhealth.data.BatteryUiState
import com.riyal.batteryhealth.data.ThemeMode
import com.riyal.batteryhealth.ui.components.GlassCard
import com.riyal.batteryhealth.ui.theme.RiyalColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: BatteryUiState,
    onUpdateSettings: (AppSettings) -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    onOpenPermissionsDialog: () -> Unit,
    onOpenSettingsHealthPrompt: () -> Unit,
    onExportHistoryJson: () -> Unit,
    onImportHistoryJson: () -> Unit,
    onExportTxt: () -> Unit,
    onExportCsv: () -> Unit,
    onResetAll: () -> Unit
) {
    val context = LocalContext.current
    val s = state.settings
    var designInput by remember(s.designCapacityMah) { mutableStateOf(s.designCapacityMah.toString()) }
    var fullCapInput by remember(s.manualFullCapacityMah) {
        mutableStateOf(if (s.manualFullCapacityMah > 0) s.manualFullCapacityMah.toString() else "")
    }
    var cyclesInput by remember(s.manualCycleCount) {
        mutableStateOf(if (s.manualCycleCount >= 0) s.manualCycleCount.toString() else "")
    }
    var showResetDialog by remember { mutableStateOf(false) }

    val canWriteSettings = Settings.System.canWrite(context)
    var screenTimeoutMs by remember(canWriteSettings) {
        mutableStateOf(
            runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
            }.getOrDefault(60_000)
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset all local data?") },
            text = { Text("This clears saved charging sessions, health history, calibration values, and preferences.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onResetAll()
                }) {
                    Text("Reset", color = RiyalColors.Coral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "All features unlocked • Zero ads • Open source",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Settings Battery Health & Calibration
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = RiyalColors.OrangeGlow)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Battery Health & Calibration", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Battery Health from Settings", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (s.settingsHealthPercent in 1..100) "Currently set to ${s.settingsHealthPercent}%" else "Not set yet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = onOpenSettingsHealthPrompt) {
                            Text(if (s.settingsHealthPercent in 1..100) "Edit" else "Set")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    state.estimatedPowerProfileMah?.let { pp ->
                        Text(
                            text = "Device PowerProfile reports ~${pp.toInt()} mAh rated capacity.",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiyalColors.Cyan
                        )
                    }
                    OutlinedTextField(
                        value = designInput,
                        onValueChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(5)
                            designInput = clean
                            clean.toIntOrNull()?.takeIf { it in 500..25_000 }?.let {
                                onUpdateSettings(s.copy(designCapacityMah = it))
                            }
                        },
                        label = { Text("Original / Rated Capacity (mAh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fullCapInput,
                            onValueChange = { v ->
                                val clean = v.filter { it.isDigit() }.take(5)
                                fullCapInput = clean
                                onUpdateSettings(s.copy(manualFullCapacityMah = clean.toIntOrNull() ?: 0))
                            },
                            label = { Text("Full Cap Override") },
                            placeholder = { Text("Auto") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cyclesInput,
                            onValueChange = { v ->
                                val clean = v.filter { it.isDigit() }.take(5)
                                cyclesInput = clean
                                onUpdateSettings(s.copy(manualCycleCount = clean.toIntOrNull() ?: -1))
                            },
                            label = { Text("Cycle Override") },
                            placeholder = { Text("Auto") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Exact Backup And Restore Card (matching Screenshot 3)
        item {
            GlassCard {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backup And Restore", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Your history is also kept in Android's own backup (your Google account), if backup is on in your phone's settings. Export saves it as a file you choose. Import replaces this phone's history with the file's.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onExportHistoryJson, modifier = Modifier.weight(1f)) {
                            Text("Export History")
                        }
                        OutlinedButton(onClick = onImportHistoryJson, modifier = Modifier.weight(1f)) {
                            Text("Import History")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onExportTxt, modifier = Modifier.weight(1f)) {
                            Text("Export TXT")
                        }
                        OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                            Text("Export CSV")
                        }
                    }
                }
            }
        }

        // Exact Home Screen Widget Card (matching Screenshot 3)
        item {
            GlassCard {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Home Screen Widget", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Long-press your home screen → Widgets → Riyal Battery Health. Make it bigger to see more.\n\nThere are also small widgets for Temperature, Charging Power, Voltage, Battery Status and Top Battery Use.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ToggleRow(
                        title = "Glass Style",
                        subtitle = "See-through background that lets the wallpaper show. Off uses solid dark.",
                        checked = s.widgetGlassStyle,
                        onCheckedChange = { onUpdateSettings(s.copy(widgetGlassStyle = it)) }
                    )
                }
            }
        }

        // Permissions Setup Shortcut
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = RiyalColors.Emerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Permissions & Shizuku", style = MaterialTheme.typography.titleMedium)
                    }
                    Button(onClick = onOpenPermissionsDialog, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Permissions Setup")
                    }
                }
            }
        }

        // WRITE_SETTINGS Power-Saver Tweaks
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BatterySaver, contentDescription = null, tint = RiyalColors.Cyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Quick Power-Saver Tweaks", style = MaterialTheme.typography.titleMedium)
                    }
                    if (!canWriteSettings) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Modify System Settings")
                        }
                    } else {
                        Text("Screen Timeout (current: ${screenTimeoutMs / 1000}s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15_000 to "15s", 30_000 to "30s", 60_000 to "1m", 120_000 to "2m", 300_000 to "5m").forEach { (ms, label) ->
                                FilterChip(
                                    selected = screenTimeoutMs == ms,
                                    onClick = {
                                        runCatching {
                                            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
                                            screenTimeoutMs = ms
                                            Toast.makeText(context, "Screen timeout set to $label", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monitoring & Alerts
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = RiyalColors.Amber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Monitoring & Care Alerts", style = MaterialTheme.typography.titleMedium)
                    }
                    ToggleRow("Background Monitoring", "Tracks SOT, Wi-Fi/Data, overnight drain & widgets", s.monitoringEnabled, onToggleMonitoring)
                    ToggleRow("Auto-start on Boot", "Resume monitor & JobService after restart", s.startOnBoot) {
                        onUpdateSettings(s.copy(startOnBoot = it))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow("Charge Limit Alert", "Notify at ${s.chargeLimitPercent}% while charging", s.chargeLimitAlertEnabled) {
                        onUpdateSettings(s.copy(chargeLimitAlertEnabled = it))
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = s.chargeLimitAlertEnabled) {
                        Slider(value = s.chargeLimitPercent.toFloat(), onValueChange = { onUpdateSettings(s.copy(chargeLimitPercent = it.roundToInt())) }, valueRange = 50f..100f, steps = 9)
                    }
                    ToggleRow("High Temperature Alert", "Notify at ${s.highTempThresholdC}°C or higher", s.highTempAlertEnabled) {
                        onUpdateSettings(s.copy(highTempAlertEnabled = it))
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = s.highTempAlertEnabled) {
                        Slider(value = s.highTempThresholdC.toFloat(), onValueChange = { onUpdateSettings(s.copy(highTempThresholdC = it.roundToInt())) }, valueRange = 35f..50f, steps = 14)
                    }
                    ToggleRow("Low Battery Alert", "Notify at ${s.lowBatteryThresholdPercent}% while discharging", s.lowBatteryAlertEnabled) {
                        onUpdateSettings(s.copy(lowBatteryAlertEnabled = it))
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = s.lowBatteryAlertEnabled) {
                        Slider(value = s.lowBatteryThresholdPercent.toFloat(), onValueChange = { onUpdateSettings(s.copy(lowBatteryThresholdPercent = it.roundToInt())) }, valueRange = 5f..35f, steps = 5)
                    }
                }
            }
        }

        // UI Style, Theme & Units
        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = RiyalColors.OrangeGlow)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Appearance & UI Style", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "UI Style",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = if (s.uiStyle == com.riyal.batteryhealth.data.UiStyle.LIQUID_GLASS) {
                            "Liquid Glass: dual-tone frosted translucency with specular borders & spring lens bar."
                        } else {
                            "Minimalist: flat clean Pixel-like surfaces, zero glow, maximum clarity & efficiency."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.riyal.batteryhealth.data.UiStyle.entries.forEach { style ->
                            FilterChip(
                                selected = s.uiStyle == style,
                                onClick = { onUpdateSettings(s.copy(uiStyle = style)) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = s.themeMode == mode,
                                onClick = { onUpdateSettings(s.copy(themeMode = mode)) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    ToggleRow("Use Fahrenheit (°F)", "Switch between °C and °F", s.useFahrenheit) {
                        onUpdateSettings(s.copy(useFahrenheit = it))
                    }
                    ToggleRow("Invert Current Polarity", "Flip +/- mA sign if your phone reports inverted", s.invertCurrentSign) {
                        com.riyal.batteryhealth.nativecore.RustCore.resetFilter()
                        onUpdateSettings(s.copy(invertCurrentSign = it))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Battery Cell Type (Power Flow)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = "OnePlus / Oppo / Realme SuperVOOC phones use Dual-Cell (2S) reporting single-cell voltage — pick 2S if wattage looks halved.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Auto", 1 to "Single (1S)", 2 to "Dual (2S ×2 W)").forEach { (mode, label) ->
                            FilterChip(
                                selected = s.dualCellMode == mode,
                                onClick = {
                                    com.riyal.batteryhealth.nativecore.RustCore.resetFilter()
                                    onUpdateSettings(s.copy(dualCellMode = mode))
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Reset
        item {
            OutlinedButton(
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RiyalColors.Coral)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset All Data")
            }
        }

        // About & Inbuilt App Updater
        item {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val currentVersion = remember {
                runCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
                }.getOrDefault("1.0")
            }
            var checking by remember { mutableStateOf(false) }
            var downloading by remember { mutableStateOf(false) }
            var downloadProgress by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            var updateStatus by remember { mutableStateOf("Tap Check for Updates to query GitHub Releases.") }
            var availableRelease by remember { mutableStateOf<com.riyal.batteryhealth.updater.AppUpdater.ReleaseInfo?>(null) }
            var pendingApkFile by remember { mutableStateOf<java.io.File?>(null) }

            GlassCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KyotoByte Here",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Riyal Battery Health • Version $currentVersion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        com.riyal.batteryhealth.ui.components.PillBadge(
                            text = "v$currentVersion",
                            color = RiyalColors.Emerald
                        )
                    }

                    Text(
                        text = "Free, ad-free, open-source battery health monitor with a native Rust core. Internet permission is used only when you tap Check for Updates.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "App Updater (GitHub Releases)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = updateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (availableRelease != null) RiyalColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    androidx.compose.animation.AnimatedVisibility(visible = downloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            com.riyal.batteryhealth.ui.components.SleekProgressBar(
                                progress = downloadProgress,
                                color = RiyalColors.Orange,
                                height = 6.dp
                            )
                            Text(
                                text = "Downloading update… ${(downloadProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    availableRelease?.let { rel ->
                        if (rel.notes.isNotBlank()) {
                            Text(
                                text = rel.notes.take(400),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (checking || downloading) return@Button
                                checking = true
                                availableRelease = null
                                pendingApkFile = null
                                updateStatus = "Checking GitHub Releases…"
                                scope.launch {
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.riyal.batteryhealth.updater.AppUpdater.checkForUpdate(currentVersion)
                                    }
                                    checking = false
                                    when (result) {
                                        is com.riyal.batteryhealth.updater.AppUpdater.CheckResult.UpdateAvailable -> {
                                            availableRelease = result.release
                                            updateStatus = "Update available: ${result.release.title} (${result.release.tagName})"
                                        }
                                        is com.riyal.batteryhealth.updater.AppUpdater.CheckResult.UpToDate -> {
                                            val tagNote = result.latestTag?.let { " (latest: $it)" } ?: ""
                                            updateStatus = "You're up to date on v${result.currentVersion}$tagNote."
                                        }
                                        is com.riyal.batteryhealth.updater.AppUpdater.CheckResult.Error -> {
                                            updateStatus = "Check failed: ${result.message}"
                                        }
                                    }
                                }
                            },
                            enabled = !checking && !downloading,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (checking) "Checking…" else "Check Updates", maxLines = 1)
                        }

                        availableRelease?.let { rel ->
                            Button(
                                onClick = {
                                    val ready = pendingApkFile
                                    if (ready != null && ready.exists()) {
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                                            !context.packageManager.canRequestPackageInstalls()
                                        ) {
                                            Toast.makeText(context, "Allow 'Install unknown apps', then tap Install again", Toast.LENGTH_LONG).show()
                                            com.riyal.batteryhealth.updater.AppUpdater.openInstallUnknownAppsSettings(context)
                                        } else {
                                            runCatching {
                                                com.riyal.batteryhealth.updater.AppUpdater.launchInstaller(context, ready)
                                            }.onFailure {
                                                Toast.makeText(context, "Installer error: ${it.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        return@Button
                                    }
                                    if (rel.apkDownloadUrl == null) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl))) }
                                        return@Button
                                    }
                                    downloading = true
                                    downloadProgress = 0f
                                    updateStatus = "Downloading ${rel.apkFileName}…"
                                    scope.launch {
                                        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            com.riyal.batteryhealth.updater.AppUpdater.downloadApk(context, rel) { p ->
                                                downloadProgress = p
                                            }
                                        }
                                        downloading = false
                                        when (res) {
                                            is com.riyal.batteryhealth.updater.AppUpdater.DownloadResult.ReadyToInstall -> {
                                                pendingApkFile = res.file
                                                updateStatus = "Download complete — launching installer."
                                                runCatching {
                                                    com.riyal.batteryhealth.updater.AppUpdater.launchInstaller(context, res.file)
                                                }.onFailure {
                                                    Toast.makeText(context, "Installer error: ${it.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            is com.riyal.batteryhealth.updater.AppUpdater.DownloadResult.NeedsInstallPermission -> {
                                                pendingApkFile = res.file
                                                updateStatus = "Allow 'Install unknown apps', then tap Install."
                                                com.riyal.batteryhealth.updater.AppUpdater.openInstallUnknownAppsSettings(context)
                                            }
                                            is com.riyal.batteryhealth.updater.AppUpdater.DownloadResult.Error -> {
                                                updateStatus = "Update failed: ${res.message}"
                                            }
                                        }
                                    }
                                },
                                enabled = !downloading,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = RiyalColors.Emerald)
                            ) {
                                Text(if (pendingApkFile != null) "Install" else "Download", maxLines = 1)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(com.riyal.batteryhealth.updater.AppUpdater.REPO_URL))
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("GitHub Source", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cb.setPrimaryClip(
                                    android.content.ClipData.newPlainText(
                                        "GitHub Repository",
                                        com.riyal.batteryhealth.updater.AppUpdater.REPO_URL
                                    )
                                )
                                Toast.makeText(context, "Copied GitHub link", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copy Link", maxLines = 1)
                        }
                    }

                    Text(
                        text = com.riyal.batteryhealth.updater.AppUpdater.REPO_URL,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
