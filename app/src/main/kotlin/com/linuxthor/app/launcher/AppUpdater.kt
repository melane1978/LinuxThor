package com.linuxthor.app.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.Display
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

enum class InstallLaunchOutcome {
    LAUNCHED_INSTALLER,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FAILED
}

/**
 * Checks GitHub Releases for newer LinuxThor builds, downloads the signed release APK
 * into private app cache, and hands it off to Android's package installer via FileProvider.
 */
object AppUpdater {

    const val GITHUB_REPO = "melane1978/LinuxThor"
    const val GITHUB_API_LATEST = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    const val GITHUB_RELEASES_URL = "https://github.com/$GITHUB_REPO/releases"
    private const val MAX_APK_SIZE_BYTES = 300L * 1024L * 1024L // 300 MB safety cap
    private const val STALE_APK_MAX_AGE_MS = 24L * 60L * 60L * 1000L // 24 hours

    private val allowedApkHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    /**
     * Validates that a URL uses HTTPS (blocks cleartext http://, file://, javascript:, etc.).
     */
    fun isSafeHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return runCatching {
            val parsed = URL(url.trim())
            parsed.protocol.equals("https", ignoreCase = true) && parsed.host.isNotBlank()
        }.getOrDefault(false)
    }

    /**
     * Validates that an APK download URL is HTTPS and hosted on a trusted GitHub release domain.
     */
    fun isTrustedApkDownloadUrl(url: String?): Boolean {
        if (!isSafeHttpsUrl(url)) return false
        return runCatching {
            val host = URL(url!!.trim()).host.lowercase()
            host in allowedApkHosts || host.endsWith(".githubusercontent.com")
        }.getOrDefault(false)
    }

    /**
     * Removes cached APK installer files older than 24 hours to reclaim internal storage.
     */
    fun cleanupStaleApks(context: Context, nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (nowMs - file.lastModified()) > STALE_APK_MAX_AGE_MS) {
                    file.delete()
                }
            }
        }
    }

    fun getInstalledVersion(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName?.trim().takeIf { !it.isNullOrEmpty() } ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    /**
     * Compares dotted semantic versions (e.g. "v1.2.0" vs "1.1.0") safely.
     */
    fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = parseVersionParts(remote)
        val cParts = parseVersionParts(current)
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".").mapNotNull { it.toIntOrNull() }
    }

    /**
     * Pure JSON parser for GitHub's `/releases/latest` response so it can be unit tested.
     */
    fun parseLatestReleaseJson(
        rawJson: String,
        defaultReleasesUrl: String = GITHUB_RELEASES_URL
    ): ReleaseInfo? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val tag = obj.optString("tag_name", "").trim()
            if (tag.isEmpty()) return null
            val version = tag.removePrefix("v").removePrefix("V")
            val notes = obj.optString("body", "").trim()
            val htmlUrl = obj.optString("html_url", defaultReleasesUrl).ifBlank { defaultReleasesUrl }

            var apkUrl: String? = null
            var apkName: String? = null
            var apkSize = 0L

            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            ReleaseInfo(
                tagName = tag,
                versionName = version,
                releaseNotes = notes,
                apkUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize,
                htmlUrl = htmlUrl
            )
        }.getOrNull()
    }

    fun fetchLatestRelease(repo: String = GITHUB_REPO): Result<ReleaseInfo> {
        return runCatching {
            val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
            val fallbackHtml = "https://github.com/$repo/releases"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LinuxThor-Android")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("GitHub returned HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseLatestReleaseJson(body, defaultReleasesUrl = fallbackHtml)
                    ?: error("Could not parse release info from GitHub")
            } finally {
                conn.disconnect()
            }
        }
    }

    fun downloadApk(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit
    ): Result<File> {
        return runCatching {
            if (!isTrustedApkDownloadUrl(url)) {
                error("Blocked untrusted APK URL")
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached APKs to keep storage lean
            dir.listFiles()?.forEach { old -> runCatching { old.delete() } }

            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val outFile = File(dir, safeName.ifBlank { "LinuxThor-update.apk" })

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "LinuxThor-Android")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Download failed (HTTP $code)")
                }
                // Verify final destination after redirects is still HTTPS
                if (!isSafeHttpsUrl(conn.url?.toString())) {
                    error("Blocked insecure redirect")
                }
                val totalBytes = conn.contentLengthLong
                if (totalBytes > MAX_APK_SIZE_BYTES) {
                    error("APK exceeds maximum allowed size")
                }
                var downloadedBytes = 0L
                val buffer = ByteArray(16 * 1024)

                conn.inputStream.use { input ->
                    outFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloadedBytes += read
                            if (downloadedBytes > MAX_APK_SIZE_BYTES) {
                                error("APK exceeds maximum allowed size")
                            }
                            output.write(buffer, 0, read)
                            if (totalBytes > 0L) {
                                onProgress((downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
                if (!outFile.exists() || outFile.length() == 0L) {
                    error("Downloaded APK file is empty")
                }
                outFile
            } catch (e: Throwable) {
                runCatching { outFile.delete() }
                throw e
            } finally {
                conn.disconnect()
            }
        }
    }

    fun installApk(context: Context, apkFile: File): InstallLaunchOutcome {
        if (!apkFile.exists()) return InstallLaunchOutcome.FAILED

        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startOnTopDisplay(context, permIntent)
            return InstallLaunchOutcome.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        return runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startOnTopDisplay(context, installIntent)
            InstallLaunchOutcome.LAUNCHED_INSTALLER
        }.getOrDefault(InstallLaunchOutcome.FAILED)
    }

    fun openReleasesInBrowser(context: Context, url: String = GITHUB_RELEASES_URL) {
        if (!isSafeHttpsUrl(url)) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startOnTopDisplay(context, intent)
    }

    private fun startOnTopDisplay(context: Context, intent: Intent) {
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
        runCatching { context.startActivity(intent, options.toBundle()) }
            .onFailure { runCatching { context.startActivity(intent) } }
    }
}
