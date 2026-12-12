package com.linuxthor.app.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BundledCoreManifest(
    val updatedDate: String = "",
    val cores: List<BundledCoreInfo> = emptyList()
)

@Serializable
data class BundledCoreInfo(
    val coreSo: String,
    val displayName: String,
    val platformLabel: String,
    val buildbotZip: String,
    val bundledDate: String,
    val bundledEpochMs: Long = 0L
)

data class CoreUpdateStatus(
    val info: BundledCoreInfo,
    val installed: Boolean,
    val remoteDate: String? = null,
    val updateAvailable: Boolean = false
)

/**
 * Loads bundled Thor Engine core metadata and checks Libretro Buildbot via lightweight HTTP HEAD
 * requests to report when newer upstream arm64-v8a builds are available.
 */
object LibretroCoreRepository {

    private const val ASSET_NAME = "thor_cores.json"
    private const val BUILDBOT_BASE = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/"
    private const val UPDATE_TOLERANCE_MS = 3_600_000L // 1 hour

    private val json = Json { ignoreUnknownKeys = true }

    fun loadManifest(context: Context): BundledCoreManifest {
        return runCatching {
            context.assets.open(ASSET_NAME).bufferedReader().use { reader ->
                json.decodeFromString(BundledCoreManifest.serializer(), reader.readText())
            }
        }.getOrDefault(BundledCoreManifest())
    }

    fun loadLocalStatuses(context: Context): List<CoreUpdateStatus> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        return loadManifest(context).cores.map { core ->
            CoreUpdateStatus(
                info = core,
                installed = File(nativeDir, core.coreSo).exists()
            )
        }
    }

    /** Checks Libretro Buildbot Last-Modified headers for every bundled core. */
    fun checkOnlineUpdates(context: Context): List<CoreUpdateStatus> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        return loadManifest(context).cores.map { core ->
            val installed = File(nativeDir, core.coreSo).exists()
            val remoteMs = fetchRemoteLastModifiedMs(BUILDBOT_BASE + core.buildbotZip)
            val remoteDate = remoteMs?.let(::formatUtcDate)
            val hasUpdate = remoteMs != null &&
                core.bundledEpochMs > 0L &&
                remoteMs > core.bundledEpochMs + UPDATE_TOLERANCE_MS
            CoreUpdateStatus(
                info = core,
                installed = installed,
                remoteDate = remoteDate,
                updateAvailable = hasUpdate
            )
        }
    }

    private fun fetchRemoteLastModifiedMs(url: String): Long? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", "LinuxThor-Android")
            }
            if (conn.responseCode in 200..299 && conn.lastModified > 0L) conn.lastModified else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun formatUtcDate(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochMs))
    }
}
