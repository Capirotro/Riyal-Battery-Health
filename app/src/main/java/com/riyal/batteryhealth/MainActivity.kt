package com.riyal.batteryhealth

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.riyal.batteryhealth.data.BatteryRepository
import com.riyal.batteryhealth.service.BatteryMonitorService
import com.riyal.batteryhealth.service.PairReceiver
import com.riyal.batteryhealth.ui.RiyalApp
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installLocalCrashLogger()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        runCatching { BatteryMonitorService.ensureChannels(this) }
        runCatching { PairReceiver.ensureChannel(this) }
        setContent {
            RiyalApp()
        }
    }

    private fun installLocalCrashLogger() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        if (prev is LocalCrashHandler) return
        val appCtx = applicationContext
        Thread.setDefaultUncaughtExceptionHandler(LocalCrashHandler(appCtx, prev))
    }

    private class LocalCrashHandler(
        private val context: android.content.Context,
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val header = "[$stamp] Thread=${thread.name} SDK=${android.os.Build.VERSION.SDK_INT} ${android.os.Build.MODEL}\n"
                BatteryRepository(context).saveLastCrashLog(header + sw.toString())
            }
            delegate?.uncaughtException(thread, throwable)
        }
    }
}
