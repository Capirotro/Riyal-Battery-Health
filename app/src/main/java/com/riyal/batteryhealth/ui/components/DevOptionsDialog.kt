package com.riyal.batteryhealth.ui.components

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.ui.theme.RiyalColors

/**
 * Shown before posting the Wireless ADB Pair Prompt whenever Developer Options is OFF.
 * Guides the user to enable Developer Options first, then re-checks.
 */
@Composable
fun DevOptionsRequiredDialog(
    onRecheckAndProceed: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeveloperMode,
                contentDescription = null,
                tint = RiyalColors.Amber
            )
        },
        title = {
            Text(
                text = "Turn On Developer Options First",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Wireless Debugging pairing requires Developer Options to be enabled on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "1. Open About Phone → Version (or Software info)\n" +
                        "2. Tap Build Number 7 times until you see \"You are now a developer!\"\n" +
                        "3. Come back and tap \"I Enabled It\"",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = {
                        val opened = runCatching {
                            context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                        }.isSuccess
                        if (!opened) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                .onFailure { Toast.makeText(context, "Open Settings → About Phone", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open About Phone")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onRecheckAndProceed,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RiyalColors.Orange,
                    contentColor = Color.White
                )
            ) {
                Text("I Enabled It")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
