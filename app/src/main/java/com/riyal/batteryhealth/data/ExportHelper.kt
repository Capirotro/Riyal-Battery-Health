package com.riyal.batteryhealth.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportHelper {

    private fun prepareExportDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { mkdirs() }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, title))
        }
    }

    fun exportTxtReport(
        context: Context,
        snapshot: BatterySnapshot?,
        health: HealthEstimate?,
        sessions: List<ChargeSession>,
        settings: AppSettings
    ) {
        val file = File(prepareExportDir(context), "riyal_battery_${timestamp()}.txt")
        file.writeText(BatteryReader.buildTextReport(snapshot, health, sessions, settings))
        shareFile(context, file, "text/plain", "Share Battery Health Report (TXT)")
    }

    fun exportJsonReport(
        context: Context,
        snapshot: BatterySnapshot?,
        health: HealthEstimate?,
        sessions: List<ChargeSession>
    ) {
        val root = JSONObject()
        root.put("app", "Riyal Battery Health 1.0")
        root.put("exportedAt", System.currentTimeMillis())
        if (snapshot != null) {
            root.put(
                "snapshot",
                JSONObject()
                    .put("level", snapshot.level)
                    .put("status", snapshot.statusText)
                    .put("health", snapshot.healthText)
                    .put("plugged", snapshot.pluggedText)
                    .put("voltageMv", snapshot.voltageMv)
                    .put("temperatureC", snapshot.temperatureC.toDouble())
                    .put("currentNowMa", snapshot.currentNowMa)
                    .put("powerWatts", snapshot.powerWatts)
                    .put("chargeCounterMah", snapshot.chargeCounterMah)
                    .put("cycleCount", snapshot.cycleCount)
                    .put("technology", snapshot.technology)
            )
        }
        if (health != null) {
            root.put(
                "healthEstimate",
                JSONObject()
                    .put("designCapacityMah", health.designCapacityMah)
                    .put("estimatedFullCapacityMah", health.estimatedFullCapacityMah)
                    .put("healthPercent", health.healthPercent)
                    .put("wearPercent", health.wearPercent)
                    .put("cycleCount", health.cycleCount)
                    .put("source", health.sourceLabel)
                    .put("confidence", health.confidenceLabel)
            )
        }
        val arr = JSONArray()
        sessions.forEach { s ->
            arr.put(
                JSONObject()
                    .put("startTimeMs", s.startTimeMs)
                    .put("endTimeMs", s.endTimeMs)
                    .put("startLevel", s.startLevel)
                    .put("endLevel", s.endLevel)
                    .put("gainedMah", s.gainedMah)
                    .put("avgWatts", s.avgWatts)
                    .put("peakWatts", s.peakWatts)
                    .put("peakTempC", s.peakTempC.toDouble())
                    .put("source", s.source)
            )
        }
        root.put("sessions", arr)

        val file = File(prepareExportDir(context), "riyal_battery_${timestamp()}.json")
        file.writeText(root.toString(2))
        shareFile(context, file, "application/json", "Share Battery Health Data (JSON)")
    }

    fun exportCsvSessions(
        context: Context,
        sessions: List<ChargeSession>
    ) {
        val csv = buildString {
            appendLine("startTimeMs,endTimeMs,startLevel,endLevel,gainedMah,avgWatts,peakWatts,peakTempC,source")
            sessions.forEach { s ->
                appendLine(
                    listOf(
                        s.startTimeMs,
                        s.endTimeMs,
                        s.startLevel,
                        s.endLevel,
                        s.gainedMah?.let { "%.1f".format(Locale.US, it) } ?: "",
                        "%.2f".format(Locale.US, s.avgWatts),
                        "%.2f".format(Locale.US, s.peakWatts),
                        "%.1f".format(Locale.US, s.peakTempC),
                        s.source.replace(",", " ")
                    ).joinToString(",")
                )
            }
        }
        val file = File(prepareExportDir(context), "riyal_sessions_${timestamp()}.csv")
        file.writeText(csv)
        shareFile(context, file, "text/csv", "Share Charging Sessions (CSV)")
    }

    /** Generates a clean high-resolution dark dual-tone PNG summary card and shares it locally via FileProvider. */
    fun exportHealthShareImage(
        context: Context,
        snapshot: BatterySnapshot?,
        health: HealthEstimate?,
        care: CareMetrics,
        settings: AppSettings
    ) {
        val w = 1080
        val h = 1350
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)

        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        // Dual-tone dark background
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            android.graphics.Color.parseColor("#1B2130"),
            android.graphics.Color.parseColor("#0A0C12"),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        // Subtle ambient glow
        paint.shader = android.graphics.RadialGradient(
            w * 0.2f, h * 0.14f, 680f,
            android.graphics.Color.parseColor("#2E0A84FF"),
            android.graphics.Color.TRANSPARENT,
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        // Frosted inner card
        val cardRect = android.graphics.RectF(64f, 72f, w - 64f, h - 72f)
        paint.color = android.graphics.Color.parseColor("#CC181C26")
        canvas.drawRoundRect(cardRect, 54f, 54f, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = android.graphics.Color.parseColor("#33FFFFFF")
        canvas.drawRoundRect(cardRect, 54f, 54f, paint)
        paint.style = android.graphics.Paint.Style.FILL

        // Header
        paint.color = android.graphics.Color.parseColor("#FFFFFFFF")
        paint.textSize = 54f
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        canvas.drawText("Riyal Battery Health", 124f, 180f, paint)

        paint.color = android.graphics.Color.parseColor("#FF8E95A5")
        paint.textSize = 30f
        paint.typeface = android.graphics.Typeface.DEFAULT
        val deviceName = "${android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${android.os.Build.MODEL}"
        canvas.drawText("$deviceName • Android ${android.os.Build.VERSION.RELEASE}", 124f, 228f, paint)

        // Hero Real Health ring
        val hp = health?.healthPercent
        val cx = w / 2f
        val cy = 500f
        val r = 188f
        val arcRect = android.graphics.RectF(cx - r, cy - r, cx + r, cy + r)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 28f
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        paint.color = android.graphics.Color.parseColor("#24FFFFFF")
        canvas.drawArc(arcRect, -90f, 360f, false, paint)
        paint.color = if (hp != null && hp >= 80.0) {
            android.graphics.Color.parseColor("#FF30D158")
        } else {
            android.graphics.Color.parseColor("#FF0A84FF")
        }
        val sweep = (((hp ?: 0.0) / 100.0).coerceIn(0.0, 1.0) * 360.0).toFloat()
        canvas.drawArc(arcRect, -90f, sweep, false, paint)
        paint.style = android.graphics.Paint.Style.FILL

        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.color = android.graphics.Color.WHITE
        paint.textSize = 104f
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        canvas.drawText(hp?.let { "%.1f%%".format(Locale.US, it) } ?: "—", cx, cy + 20f, paint)
        paint.color = android.graphics.Color.parseColor("#FF30D158")
        paint.textSize = 30f
        canvas.drawText(health?.confidenceLabel ?: "Collecting", cx, cy + 72f, paint)
        paint.textAlign = android.graphics.Paint.Align.LEFT

        // Details rows
        val rows = listOf(
            "Settings Reported" to (health?.settingsReportedHealthPercent?.let { "$it%" } ?: "Not set"),
            "Estimated Full Cap" to (health?.estimatedFullCapacityMah?.let { "${it.toInt()} mAh" } ?: "Collecting"),
            "Design Capacity" to "${(health?.designCapacityMah ?: settings.designCapacityMah.toDouble()).toInt()} mAh",
            "OS / App Cycles" to "${health?.cycleCount?.toString() ?: "—"} / %.1f".format(Locale.US, health?.appCountedCycles ?: 0.0),
            "Battery Care Score" to "${care.score}/100 (${care.grade})",
            "Temperature" to (snapshot?.let { BatteryReader.formatTemperature(it.temperatureC, settings.useFahrenheit) } ?: "—"),
            "Engine" to health?.sourceLabel.orEmpty().ifBlank { "Rust Core 1.0" }
        )

        var y = 800f
        rows.forEach { (k, v) ->
            paint.color = android.graphics.Color.parseColor("#FF8E95A5")
            paint.textSize = 32f
            paint.typeface = android.graphics.Typeface.DEFAULT
            canvas.drawText(k, 128f, y, paint)

            paint.color = android.graphics.Color.WHITE
            paint.textAlign = android.graphics.Paint.Align.RIGHT
            paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            canvas.drawText(v, w - 128f, y, paint)
            paint.textAlign = android.graphics.Paint.Align.LEFT

            paint.color = android.graphics.Color.parseColor("#18FFFFFF")
            canvas.drawRect(128f, y + 20f, w - 128f, y + 22f, paint)
            y += 66f
        }

        // Footer
        paint.color = android.graphics.Color.parseColor("#FF6C7484")
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.textSize = 26f
        paint.typeface = android.graphics.Typeface.DEFAULT
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
        canvas.drawText("KyotoByte Here • Riyal Battery Health v1.0 • $dateStr", cx, h - 104f, paint)

        val file = File(prepareExportDir(context), "riyal_health_${timestamp()}.png")
        file.outputStream().use { out ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        shareFile(context, file, "image/png", "Share Battery Health Card")
    }
}
