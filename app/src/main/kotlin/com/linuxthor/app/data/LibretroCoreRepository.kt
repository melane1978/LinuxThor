package com.linuxthor.app.data

import android.content.Context
import android.content.Intent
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
    val updateAvailable: Boolean = false,
    val fromCorePack: Boolean = false
)

/**
 * Loads Thor Engine core metadata (preferring the independently updatable com.linuxthor.cores
 * companion APK when installed and newer) and checks Libretro Buildbot for upstream updates.
 */
object LibretroCoreRepository {

    const val CORES_PACK_PACKAGE = "com.linuxthor.cores"
    const val CORES_GITHUB_REPO = "melane1978/LinuxThor-Cores"
    const val CORES_RELEASES_URL = "https://github.com/$CORES_GITHUB_REPO/releases"
    const val CORES_PLAYER_ACTION = "com.linuxthor.cores.ACTION_PLAY"
    const val CORES_COMMAND_ACTION = "com.linuxthor.cores.ACTION_PLAYER_COMMAND"
    const val EXTRA_COMMAND = "command"
    const val CMD_MENU = "MENU"
    const val CMD_QUICK_SAVE = "QUICK_SAVE"
    const val CMD_QUICK_LOAD = "QUICK_LOAD"
    const val CMD_CLOSE = "CLOSE"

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

    /** Returns the installed LinuxThor Cores companion APK version, or null if not installed. */
    fun getInstalledCorePackVersion(context: Context): String? {
        return runCatching {
            val info = context.packageManager.getPackageInfo(CORES_PACK_PACKAGE, 0)
            info.versionName?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /** Reads thor_cores.json from the installed com.linuxthor.cores companion APK, if present. */
    fun loadCorePackManifest(context: Context): BundledCoreManifest? {
        return runCatching {
            val resources = context.packageManager.getResourcesForApplication(CORES_PACK_PACKAGE)
            resources.assets.open(ASSET_NAME).bufferedReader().use { reader ->
                json.decodeFromString(BundledCoreManifest.serializer(), reader.readText())
            }
        }.getOrNull()
    }

    private fun getCorePackNativeDir(context: Context): String? {
        return runCatching {
            context.packageManager.getApplicationInfo(CORES_PACK_PACKAGE, 0).nativeLibraryDir
        }.getOrNull()
    }

    /**
     * Pure selection helper deciding whether a core should run from the companion Core Pack
     * or the bundled fallback based on availability and build timestamps.
     */
    fun resolveActiveCoreInfo(
        bundled: BundledCoreInfo,
        corePack: BundledCoreInfo?,
        bundledExists: Boolean,
        corePackExists: Boolean
    ): Pair<BundledCoreInfo, Boolean> {
        if (corePackExists && (!bundledExists || (corePack?.bundledEpochMs ?: 0L) >= bundled.bundledEpochMs)) {
            return (corePack ?: bundled) to true
        }
        return bundled to false
    }

    /** Returns true if either the installed Core Pack or bundled fallback has [coreSo]. */
    fun hasAnyCore(context: Context, coreSo: String): Boolean {
        if (coreSo.isBlank()) return false
        val bundledExists = File(context.applicationInfo.nativeLibraryDir, coreSo).exists()
        if (bundledExists) return true
        val packDir = getCorePackNativeDir(context) ?: return false
        return File(packDir, coreSo).exists()
    }

    /** Returns true when launching [coreSo] should delegate to the installed Core Pack APK. */
    fun shouldUseCorePackForCore(context: Context, coreSo: String): Boolean {
        if (coreSo.isBlank()) return false
        val packDir = getCorePackNativeDir(context) ?: return false
        val packExists = File(packDir, coreSo).exists()
        if (!packExists) return false

        val bundledExists = File(context.applicationInfo.nativeLibraryDir, coreSo).exists()
        if (!bundledExists) return true

        val bundledInfo = loadManifest(context).cores.firstOrNull { it.coreSo == coreSo }
        val packInfo = loadCorePackManifest(context)?.cores?.firstOrNull { it.coreSo == coreSo }
        if (bundledInfo == null) return true
        return resolveActiveCoreInfo(bundledInfo, packInfo, bundledExists = true, corePackExists = true).second
    }

    /** Sends an explicit Now Playing command broadcast to the active Core Pack player. */
    fun sendCorePackCommand(context: Context, command: String): Boolean {
        if (getInstalledCorePackVersion(context) == null) return false
        return runCatching {
            val intent = Intent(CORES_COMMAND_ACTION).apply {
                setPackage(CORES_PACK_PACKAGE)
                putExtra(EXTRA_COMMAND, command)
            }
            context.sendBroadcast(intent)
            true
        }.getOrDefault(false)
    }

    fun loadLocalStatuses(context: Context): List<CoreUpdateStatus> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val packDir = getCorePackNativeDir(context)
        val packBySo = loadCorePackManifest(context)?.cores?.associateBy { it.coreSo }.orEmpty()

        return loadManifest(context).cores.map { bundled ->
            val bundledExists = File(nativeDir, bundled.coreSo).exists()
            val packExists = packDir != null && File(packDir, bundled.coreSo).exists()
            val (activeInfo, usingPack) = resolveActiveCoreInfo(
                bundled = bundled,
                corePack = packBySo[bundled.coreSo],
                bundledExists = bundledExists,
                corePackExists = packExists
            )
            CoreUpdateStatus(
                info = activeInfo,
                installed = bundledExists || packExists,
                fromCorePack = usingPack
            )
        }
    }

    /** Checks Libretro Buildbot Last-Modified headers for every Thor Engine core. */
    fun checkOnlineUpdates(context: Context): List<CoreUpdateStatus> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val packDir = getCorePackNativeDir(context)
        val packBySo = loadCorePackManifest(context)?.cores?.associateBy { it.coreSo }.orEmpty()

        return loadManifest(context).cores.map { bundled ->
            val bundledExists = File(nativeDir, bundled.coreSo).exists()
            val packExists = packDir != null && File(packDir, bundled.coreSo).exists()
            val (activeInfo, usingPack) = resolveActiveCoreInfo(
                bundled = bundled,
                corePack = packBySo[bundled.coreSo],
                bundledExists = bundledExists,
                corePackExists = packExists
            )
            val remoteMs = fetchRemoteLastModifiedMs(BUILDBOT_BASE + activeInfo.buildbotZip)
            val remoteDate = remoteMs?.let(::formatUtcDate)
            val hasUpdate = remoteMs != null &&
                activeInfo.bundledEpochMs > 0L &&
                remoteMs > activeInfo.bundledEpochMs + UPDATE_TOLERANCE_MS
            CoreUpdateStatus(
                info = activeInfo,
                installed = bundledExists || packExists,
                remoteDate = remoteDate,
                updateAvailable = hasUpdate,
                fromCorePack = usingPack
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
