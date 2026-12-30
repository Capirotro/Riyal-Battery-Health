package com.riyal.batteryhealth.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.data.PermissionChecklist
import com.riyal.batteryhealth.ui.theme.RiyalColors

@Composable
fun PermissionsDialog(
    permissions: PermissionChecklist,
    onRequestNotifications: () -> Unit,
    onRequestShizuku: () -> Unit,
    onGrantViaShizuku: () -> Unit,
    onOpenWirelessPairing: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = RiyalColors.Emerald
            )
        },
        title = {
            Text(
                text = "Permissions Setup",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Grant the permissions you want Riyal Battery Health to use. All data stays 100% offline on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PermissionActionItem(
                    title = "Notifications",
                    desc = "Live monitor bar, alerts & Wireless ADB pairing reply.",
                    granted = permissions.notificationsGranted,
                    buttonLabel = "Allow",
                    onClick = onRequestNotifications
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionActionItem(
                    title = "Usage Access",
                    desc = "Shows top 24h foreground apps and powers the Apps Widget.",
                    granted = permissions.usageAccessGranted,
                    buttonLabel = "Open",
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionActionItem(
                    title = "Unrestricted Battery",
                    desc = "Prevents Android from killing the monitor & widgets.",
                    granted = permissions.ignoringBatteryOptimizations,
                    buttonLabel = "Allow",
                    onClick = {
                        runCatching {
                            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(i)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionActionItem(
                    title = "Modify System Settings",
                    desc = "Enables optional screen timeout & brightness saver tweaks.",
                    granted = permissions.writeSettingsGranted,
                    buttonLabel = "Open",
                    onClick = {
                        runCatching {
                            val i = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(i)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionActionItem(
                    title = "Shizuku API (Cycle Count & ASOC)",
                    desc = "Status: ${permissions.shizukuStatusLabel}",
                    granted = permissions.shizukuGranted,
                    buttonLabel = if (permissions.shizukuGranted) "Grant Perms" else "Connect",
                    onClick = {
                        if (permissions.shizukuGranted) onGrantViaShizuku() else onRequestShizuku()
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                PermissionActionItem(
                    title = "DUMP / BATTERY_STATS",
                    desc = if (permissions.dumpGranted && permissions.batteryStatsGranted) {
                        "Granted via ADB / Shizuku"
                    } else {
                        "Grant via Shizuku above or Wireless Debugging pairing."
                    },
                    granted = permissions.dumpGranted && permissions.batteryStatsGranted,
                    buttonLabel = "Pair ADB",
                    onClick = onOpenWirelessPairing
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onRefresh()
                onDismiss()
            }) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh) {
                Text("Refresh")
            }
        }
    )
}

@Composable
private fun PermissionActionItem(
    title: String,
    desc: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                if (granted) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Granted",
                        tint = RiyalColors.Emerald,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            PillBadge(text = "OK", color = RiyalColors.Emerald)
        } else {
            OutlinedButton(onClick = onClick) {
                Text(buttonLabel)
            }
        }
    }
}
