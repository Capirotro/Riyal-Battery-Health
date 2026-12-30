package com.riyal.batteryhealth.shizuku

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

enum class ShizukuState(val label: String) {
    NOT_INSTALLED("Not installed"),
    NOT_RUNNING("Installed (not running)"),
    NEEDS_PERMISSION("Running (needs permission)"),
    GRANTED("Connected & authorized")
}

object ShizukuHelper {

    const val REQUEST_CODE = 4201
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    fun isInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun getState(context: Context): ShizukuState {
        return try {
            if (!Shizuku.pingBinder()) {
                if (isInstalled(context)) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
            } else if (Shizuku.isPreV11()) {
                ShizukuState.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuState.GRANTED
            } else {
                ShizukuState.NEEDS_PERMISSION
            }
        } catch (_: Throwable) {
            if (isInstalled(context)) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
        }
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    /** Executes a shell command via Shizuku's privileged binder using the standard newProcess API. */
    fun runShellCommand(command: String): Result<String> {
        return runCatching {
            check(Shizuku.pingBinder()) { "Shizuku service is not running" }
            check(Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                "Shizuku permission not granted"
            }
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val error = process.errorStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            if (code != 0 && output.isBlank()) {
                error("Command exited with $code: $error")
            }
            output.ifBlank { error }
        }
    }

    fun readDumpsysBattery(): Result<String> = runShellCommand("dumpsys battery")

    fun grantPrivilegedPermissions(packageName: String): Result<String> {
        val cmds = listOf(
            "pm grant $packageName android.permission.BATTERY_STATS",
            "pm grant $packageName android.permission.DUMP",
            "appops set $packageName GET_USAGE_STATS allow",
            "pm grant $packageName android.permission.INTERACT_ACROSS_USERS"
        ).joinToString(" ; ")
        return runShellCommand(cmds)
    }
}
