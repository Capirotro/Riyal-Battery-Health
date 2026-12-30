package com.riyal.batteryhealth.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.riyal.batteryhealth.ui.theme.RiyalColors
import kotlin.math.roundToInt

/**
 * First-run (and editable) prompt asking what Battery Health % the phone's own
 * Settings → Battery screen displays, used for Real vs. Settings health comparison.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsHealthDialog(
    currentValue: Int,
    confirmLabel: String = "Save & Continue",
    onSave: (Int) -> Unit,
    onSkip: () -> Unit
) {
    var percent by remember { mutableIntStateOf(if (currentValue in 50..100) currentValue else 95) }
    var text by remember { mutableStateOf(percent.toString()) }

    AlertDialog(
        onDismissRequest = onSkip,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                contentDescription = null,
                tint = RiyalColors.OrangeGlow
            )
        },
        title = {
            Text(
                text = "Your Battery Health in Settings?",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "If your phone shows Maximum Capacity / Battery Health in Settings → Battery, enter it here. Riyal compares it against real measured capacity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { v ->
                        val clean = v.filter { it.isDigit() }.take(3)
                        text = clean
                        clean.toIntOrNull()?.takeIf { it in 50..100 }?.let { percent = it }
                    },
                    label = { Text("Battery Health from Settings (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = percent.toFloat(),
                    onValueChange = {
                        percent = it.roundToInt()
                        text = percent.toString()
                    },
                    valueRange = 50f..100f
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100, 95, 90, 85, 80).forEach { preset ->
                        FilterChip(
                            selected = percent == preset,
                            onClick = {
                                percent = preset
                                text = preset.toString()
                            },
                            label = { Text("$preset%") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(percent.coerceIn(50, 100)) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) {
                Text("Not shown / Skip")
            }
        }
    )
}
