package com.riyal.batteryhealth.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object AppUpdater {
    const val GITHUB_OWNER = "Capirotro"
    const val GITHUB_REPO = "Riyal-Battery-Health"
    const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val RELEASES_URL = "$REPO_URL/releases"
    private const val LATEST_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    data class ReleaseInfo(
        val tagName: String,
        val version: String,
        val title: String,
        val notes: String,
        val htmlUrl: String,
        val apkDownloadUrl: String?,
        val apkFileName: String,
        val apkSizeBytes: Long
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val currentVersion: String, val latestTag: String?) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    sealed class DownloadResult {
        data class ReadyToInstall(val file: File) : DownloadResult()
        data class NeedsInstallPermission(val file: File) : DownloadResult()
        data class Error(val message: String) : DownloadResult()
    }

    /** Manually queries GitHub Releases API (no background telemetry, called only on user tap). */
    fun checkForUpdate(currentVersion: String): CheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(LATEST_API_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RiyalBatteryHealth/$currentVersion")
            }
            val code = conn.responseCode
            if (code == 404) {
                return CheckResult.UpToDate(currentVersion, null)
            }
            if (code !in 200..299) {
                return CheckResult.Error("GitHub returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val cleanRemote = normalizeVersion(tag)
            val title = json.optString("name", tag).ifBlank { tag }
            val notes = json.optString("body", "").trim()
            val htmlUrl = json.optString("html_url", RELEASES_URL).ifBlank { RELEASES_URL }

            var apkUrl: String? = null
            var apkName = "RiyalBatteryHealth-$cleanRemote-universal.apk"
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                val candidates = mutableListOf<Triple<String, String, Long>>()
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val urlStr = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && urlStr.isNotBlank()) {
                        candidates += Triple(name, urlStr, asset.optLong("size", 0L))
                    }
                }
                val deviceAbis = Build.SUPPORTED_ABIS.orEmpty().map { it.lowercase() }
                val matched = deviceAbis.firstNotNullOfOrNull { abi ->
                    candidates.firstOrNull { (name, _, _) -> name.lowercase().contains(abi) }
                }
                    ?: candidates.firstOrNull { (name, _, _) -> name.lowercase().contains("universal") }
                    ?: candidates.firstOrNull()
                if (matched != null) {
                    apkName = matched.first.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    apkUrl = matched.second
                    apkSize = matched.third
                }
            }

            if (isNewerVersion(cleanRemote, currentVersion)) {
                CheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = tag,
                        version = cleanRemote,
                        title = title,
                        notes = notes,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize
                    )
                )
            } else {
                CheckResult.UpToDate(currentVersion, tag.ifBlank { null })
            }
        } catch (e: Exception) {
            CheckResult.Error(e.message ?: "Unable to reach GitHub")
        } finally {
            conn?.disconnect()
        }
    }

    /** Downloads a release APK into cache/updates and checks install-unknown-apps permission. */
    fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): DownloadResult {
        val downloadUrl = release.apkDownloadUrl
            ?: return DownloadResult.Error("No APK asset attached to ${release.tagName}")
        var conn: HttpURLConnection? = null
        return try {
            val dir = File(context.cacheDir, "updates").apply {
                mkdirs()
                // Clean older cached update files to save storage
                listFiles()?.forEach { runCatching { it.delete() } }
            }
            val target = File(dir, release.apkFileName)
            conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "RiyalBatteryHealth")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return DownloadResult.Error("Download failed (HTTP $code)")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var readTotal = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0L) {
                            onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (target.length() < 50_000L) {
                runCatching { target.delete() }
                return DownloadResult.Error("Downloaded file looks incomplete")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                DownloadResult.NeedsInstallPermission(target)
            } else {
                DownloadResult.ReadyToInstall(target)
            }
        } catch (e: Exception) {
            DownloadResult.Error(e.message ?: "Download failed")
        } finally {
            conn?.disconnect()
        }
    }

    fun launchInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }
        }
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').trim()

    fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = normalizeVersion(remote).split('.').mapNotNull { it.toIntOrNull() }
        val cParts = normalizeVersion(current).split('.').mapNotNull { it.toIntOrNull() }
        if (rParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}
