package com.riyal.batteryhealth.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.riyal.batteryhealth.MainActivity
import com.riyal.batteryhealth.R
import com.riyal.batteryhealth.data.BatteryRepository

/**
 * Handles the Wireless Debugging pairing notification inline reply flow.
 * Saves the entered pairing code locally and guides completion without requiring root.
 */
class PairReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        when (intent.action) {
            ACTION_SUBMIT_PAIR_CODE -> {
                val input = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_PAIR_CODE)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (input.isNotEmpty()) {
                    BatteryRepository(context).saveLastPairCode(input)
                    val openApp = PendingIntent.getActivity(
                        context,
                        3002,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    val result = NotificationCompat.Builder(context, CHANNEL_PAIR)
                        .setSmallIcon(android.R.drawable.ic_menu_manage)
                        .setContentTitle("Pairing code captured: $input")
                        .setContentText("Use this with Shizuku or `adb pair <ip:port> $input` then grant permissions in Info tab.")
                        .setStyle(
                            NotificationCompat.BigTextStyle().bigText(
                                "Captured 6-digit code $input.\nRun: adb pair <ip:port> $input\nThen run: adb shell pm grant ${context.packageName} android.permission.DUMP && adb shell pm grant ${context.packageName} android.permission.BATTERY_STATS"
                            )
                        )
                        .setAutoCancel(true)
                        .setContentIntent(openApp)
                        .build()
                    runCatching { nm.notify(NOTIFICATION_ID_PAIR, result) }
                    runCatching { Toast.makeText(context, "Pairing code $input saved", Toast.LENGTH_SHORT).show() }
                } else {
                    runCatching { nm.cancel(NOTIFICATION_ID_PAIR) }
                }
            }
            ACTION_CANCEL_PAIR -> {
                runCatching { nm.cancel(NOTIFICATION_ID_PAIR) }
            }
        }
    }

    companion object {
        const val CHANNEL_PAIR = "riyal_adb_pair"
        const val ACTION_SUBMIT_PAIR_CODE = "com.riyal.batteryhealth.action.SUBMIT_PAIR_CODE"
        const val ACTION_CANCEL_PAIR = "com.riyal.batteryhealth.action.CANCEL_PAIR"
        private const val KEY_PAIR_CODE = "pair_code"
        private const val NOTIFICATION_ID_PAIR = 3001

        fun ensureChannel(context: Context) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val ch = NotificationChannel(
                    CHANNEL_PAIR,
                    context.getString(R.string.channel_pair_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.channel_pair_desc)
                }
                nm.createNotificationChannel(ch)
            }
        }

        fun showPairingNotification(context: Context) {
            ensureChannel(context)
            val remoteInput = RemoteInput.Builder(KEY_PAIR_CODE)
                .setLabel("Enter 6-digit pairing code")
                .build()

            val submitIntent = PendingIntent.getBroadcast(
                context,
                3010,
                Intent(context, PairReceiver::class.java).apply {
                    action = ACTION_SUBMIT_PAIR_CODE
                    `package` = context.packageName
                },
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val cancelIntent = PendingIntent.getBroadcast(
                context,
                3011,
                Intent(context, PairReceiver::class.java).apply {
                    action = ACTION_CANCEL_PAIR
                    `package` = context.packageName
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Enter Code",
                submitIntent
            )
                .addRemoteInput(remoteInput)
                .build()

            val notification = NotificationCompat.Builder(context, CHANNEL_PAIR)
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setContentTitle("Wireless Debugging Pairing")
                .setContentText("Tap 'Enter Code' after opening Pair device with pairing code.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(false)
                .addAction(replyAction)
                .addAction(0, "Dismiss", cancelIntent)
                .build()

            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID_PAIR, notification)
            }
        }
    }
}
