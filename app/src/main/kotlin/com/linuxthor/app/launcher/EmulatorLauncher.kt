package com.linuxthor.app.launcher

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.view.Display
import androidx.core.content.FileProvider
import com.linuxthor.app.data.EmulatorLaunchMode
import com.linuxthor.app.data.EmulatorOption
import com.linuxthor.app.data.GameItem
import com.linuxthor.app.data.LibretroCoreRepository
import com.linuxthor.app.player.BuiltInRetroActivity
import java.io.File
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class RetroArchHistoryEntry(
    val romPath: String,
    val corePath: String,
    val coreName: String
)

data class RetroArchHistorySnapshot(
    val filePath: String?,
    val lastModifiedMs: Long,
    val fileLength: Long,
    val topEntry: RetroArchHistoryEntry?
)

sealed class LaunchResult {
    data class Success(val message: String) : LaunchResult()
    data class CorruptedFile(val message: String) : LaunchResult()
    data class Error(val message: String) : LaunchResult()
}

/**
 * Resolves installed emulator packages and launches ROMs with emulator-specific Android Intents.
 */
object EmulatorLauncher {

    fun findInstalledPackage(context: Context, option: EmulatorOption): String? {
        if (option.launchMode == EmulatorLaunchMode.BUILT_IN_LIBRETRO) {
            val coreName = option.retroArchCore ?: return null
            if (!LibretroCoreRepository.hasAnyCore(context, coreName)) return null
            return if (LibretroCoreRepository.shouldUseCorePackForCore(context, coreName)) {
                LibretroCoreRepository.CORES_PACK_PACKAGE
            } else {
                context.packageName
            }
        }
        val pm = context.packageManager
        for (pkg in option.packageNames) {
            if (isPackageInstalled(pm, pkg)) return pkg
        }
        return null
    }

    fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launch(context: Context, game: GameItem, option: EmulatorOption): LaunchResult {
        val romFile = File(game.filePath)
        if (!romFile.exists()) {
            return LaunchResult.Error("ROM file not found: ${game.fileName}")
        }
        if (looksCorruptedOrEmpty(romFile)) {
            return LaunchResult.CorruptedFile("Corrupted/incomplete ROM: ${game.fileName}")
        }

        val pkg = findInstalledPackage(context, option)
            ?: return LaunchResult.Error("${option.displayName} is not installed on this device.")

        val canonicalFile = runCatching { romFile.canonicalFile }.getOrDefault(romFile)

        // Always prefer our authorized FileProvider content:// URI for emulators that read
        // ContentResolver streams directly (Azahar, melonDS, Dolphin, Cemu, PPSSPP).
        val contentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", canonicalFile)
        }.getOrNull()
        val safTreeUri = buildExternalTreeDocumentUri(canonicalFile)
        val safUri = safTreeUri ?: buildExternalDocumentUri(canonicalFile)
        val preferredUri = contentUri ?: safUri

        val candidateIntents = when (option.launchMode) {
            EmulatorLaunchMode.BUILT_IN_LIBRETRO -> buildThorEngineIntents(
                context = context,
                game = game,
                canonicalFile = canonicalFile,
                contentUri = contentUri,
                coreFileName = option.retroArchCore.orEmpty()
            )
            EmulatorLaunchMode.RETROARCH -> {
                // Ensure a previously hung RetroArch instance (e.g. from a missing core) is cleared first
                clearHungBackgroundEmulator(context, option)
                listOf(buildRetroArchIntent(context, pkg, option, canonicalFile))
            }
            EmulatorLaunchMode.AZAHAR -> listOf(
                buildAzaharIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.MELONDS -> listOf(
                buildMelonDsIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.DOLPHIN -> listOf(
                buildDolphinIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.PPSSPP -> listOf(
                buildPpssppIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.NETHERSX2 -> {
                clearHungBackgroundEmulator(context, option)
                listOf(
                    // NetherSX2/AetherSX2 FileHelper.statFile() expects a DocumentsContract tree URI
                    // or canonical path (FileProvider's 1-column cursor triggers CursorWindow errors).
                    buildNetherSx2Intent(pkg, canonicalFile, safUri, useMainActivity = false),
                    buildNetherSx2Intent(pkg, canonicalFile, safUri, useMainActivity = true)
                )
            }
            EmulatorLaunchMode.DUCKSTATION -> {
                clearHungBackgroundEmulator(context, option)
                listOf(
                    // DuckStation uses the same SAF bootPath convention as NetherSX2/AetherSX2.
                    buildDuckStationIntent(pkg, canonicalFile, safUri, useMainActivity = false),
                    buildDuckStationIntent(pkg, canonicalFile, safUri, useMainActivity = true)
                )
            }
            EmulatorLaunchMode.CEMU -> listOf(
                buildCemuIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.GENERIC_VIEW -> listOf(
                buildGenericViewIntent(pkg, canonicalFile, preferredUri)
            )
            EmulatorLaunchMode.CUSTOM_INTENT -> listOf(
                buildCustomIntent(context, pkg, option, canonicalFile, preferredUri)
            )
        }

        // Try emulator-specific direct launch intents first
        val grantUri = if (
            option.launchMode == EmulatorLaunchMode.NETHERSX2 ||
            option.launchMode == EmulatorLaunchMode.DUCKSTATION ||
            option.launchMode == EmulatorLaunchMode.BUILT_IN_LIBRETRO
        ) null else contentUri
        for (intent in candidateIntents) {
            if (tryStartActivity(context, intent, pkg, grantUri)) {
                return LaunchResult.Success("Launching ${game.cleanTitle} in ${option.displayName}")
            }
        }

        // Fallback 1: generic ACTION_VIEW with authorized FileProvider content:// URI
        val fallbackView = buildGenericViewIntent(pkg, romFile, preferredUri)
        if (tryStartActivity(context, fallbackView, pkg, contentUri)) {
            return LaunchResult.Success("Launching ${game.cleanTitle} in ${option.displayName}")
        }

        // Fallback 2: open the emulator app directly so the user can pick the game inside it
        val launchApp = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launchApp != null && tryStartActivity(context, launchApp, pkg, null)) {
            return LaunchResult.Success("Opened ${option.displayName} (select ${game.cleanTitle} inside)")
        }

        return LaunchResult.Error("Could not start ${option.displayName}. Open it once manually to grant folder access.")
    }

    private fun buildThorEngineIntents(
        context: Context,
        game: GameItem,
        canonicalFile: File,
        contentUri: Uri?,
        coreFileName: String
    ): List<Intent> {
        val builtInIntent = BuiltInRetroActivity.createIntent(
            context = context,
            romPath = canonicalFile.absolutePath,
            coreFileName = coreFileName,
            gameId = game.id,
            gameTitle = game.cleanTitle
        )
        if (!LibretroCoreRepository.shouldUseCorePackForCore(context, coreFileName)) {
            return listOf(builtInIntent)
        }
        val corePackIntent = Intent(LibretroCoreRepository.CORES_PLAYER_ACTION).apply {
            setPackage(LibretroCoreRepository.CORES_PACK_PACKAGE)
            if (contentUri != null) {
                setDataAndType(contentUri, "application/octet-stream")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            putExtra("rom_path", canonicalFile.absolutePath)
            putExtra("rom_name", canonicalFile.name)
            putExtra("core_name", coreFileName)
            putExtra("game_id", game.id)
            putExtra("game_title", game.cleanTitle)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return listOf(corePackIntent, builtInIntent)
    }

    private fun buildRetroArchIntent(
        context: Context,
        pkg: String,
        option: EmulatorOption,
        romFile: File
    ): Intent {
        val coreName = option.retroArchCore ?: ""
        val corePath = "/data/user/0/$pkg/cores/$coreName"
        val externalStorage = Environment.getExternalStorageDirectory().absolutePath
        val configPath = "$externalStorage/Android/data/$pkg/files/retroarch.cfg"

        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(
                pkg,
                option.activityClass ?: "com.retroarch.browser.retroactivity.RetroActivityFuture"
            )
            putExtra("ROM", romFile.absolutePath)
            putExtra("LIBRETRO", corePath)
            putExtra("CONFIGFILE", configPath)
            putExtra("DATADIR", "/data/user/0/$pkg")
            putExtra("SDCARD", externalStorage)
            putExtra("EXTERNAL", "$externalStorage/Android/data/$pkg/files")
            runCatching {
                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                putExtra("APK", appInfo.sourceDir)
            }
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
    }

    /**
     * Requests Android to clean up a backgrounded/hung emulator process before relaunching
     * so RetroArch does not ANR by delivering a new game Intent to a frozen Activity.
     */
    fun clearHungBackgroundEmulator(context: Context, option: EmulatorOption) {
        val pkg = findInstalledPackage(context, option) ?: return
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.killBackgroundProcesses(pkg)
        }
    }

    private fun buildAzaharIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "org.citra.citra_emu.activities.EmulationActivity")
            setDataAndType(uri, "application/octet-stream")
            putExtra("SelectedGame", uri.toString())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildMelonDsIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent("me.magnum.melonds.LAUNCH_ROM").apply {
            component = ComponentName(pkg, "me.magnum.melonds.ui.emulator.EmulatorActivity")
            data = uri
            putExtra("uri", uri.toString())
            putExtra("PATH", romFile.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildDolphinIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uriStr = targetUri?.toString() ?: romFile.absolutePath
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, "org.dolphinemu.dolphinemu.ui.main.MainActivity")
            putExtra("AutoStartFile", uriStr)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildPpssppIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "org.ppsspp.ppsspp.PpssppActivity")
            setDataAndType(uri, "*/*")
            putExtra("org.ppsspp.ppsspp.Shortcuts", uri.toString())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildNetherSx2Intent(
        pkg: String,
        romFile: File,
        targetUri: Uri?,
        useMainActivity: Boolean
    ): Intent {
        val activity = if (useMainActivity) {
            "xyz.aethersx2.android.MainActivity"
        } else {
            "xyz.aethersx2.android.EmulationActivity"
        }
        return buildSafBootIntent(pkg, activity, romFile, targetUri)
    }

    private fun buildDuckStationIntent(
        pkg: String,
        romFile: File,
        targetUri: Uri?,
        useMainActivity: Boolean
    ): Intent {
        val activity = if (useMainActivity) {
            "com.github.stenzek.duckstation.MainActivity"
        } else {
            "com.github.stenzek.duckstation.EmulationActivity"
        }
        return buildSafBootIntent(pkg, activity, romFile, targetUri)
    }

    /** Shared direct-boot Intent for SAF-based emulators (NetherSX2 & DuckStation). */
    private fun buildSafBootIntent(
        pkg: String,
        activity: String,
        romFile: File,
        targetUri: Uri?
    ): Intent {
        val bootTarget = targetUri?.toString() ?: romFile.absolutePath
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, activity)
            putExtra("bootPath", bootTarget)
            targetUri?.let { putExtra("bootUri", it.toString()) }
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    private fun buildCemuIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "info.cemu.cemu.emulation.EmulationActivity")
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // Container/ROM formats that always carry a non-zero header in the first 16 bytes
    // (deliberately excludes .iso/.bin/.cue which legitimately begin with 32 KB of zero padding)
    private val headeredRomExtensions = setOf(
        "zip", "7z", "rvz", "chd", "cso", "gcz", "pbp",
        "nes", "z64", "v64", "n64", "gba", "3ds", "cci", "cia", "wua"
    )

    /**
     * Fast (<1ms) sanity check that catches 0-byte files or interrupted/zero-filled transfers
     * so the user gets a clear error instead of a silent emulator crash.
     */
    fun looksCorruptedOrEmpty(file: File): Boolean {
        if (!file.exists() || !file.isFile) return true
        if (file.length() == 0L) return true
        val ext = file.extension.lowercase()
        if (ext !in headeredRomExtensions) return false
        val zeroHeader = runCatching {
            val header = ByteArray(16)
            val read = file.inputStream().use { it.read(header) }
            read > 0 && header.take(read).all { it == 0.toByte() }
        }.getOrDefault(false)
        if (zeroHeader) return true

        // For ZIP archives, validate the Central Directory footer (<1ms) to catch
        // interrupted/truncated transfers that start with "PK" but lack an archive ending.
        if (ext == "zip") {
            return runCatching {
                ZipFile(file).use { zip -> zip.size() == 0 }
            }.getOrDefault(true)
        }
        return false
    }

    /**
     * Resolves exact on-disk casing for each path segment under [volumeRoot] so Android SAF URIs
     * (which are case-sensitive, e.g. primary:Roms vs primary:ROMs) match granted tree permissions.
     */
    internal fun resolveExactCaseRelativePath(volumeRoot: File, relPath: String): String {
        if (!volumeRoot.isDirectory) return relPath
        var current = volumeRoot
        val resolved = ArrayList<String>()
        for (segment in relPath.split('/').filter { it.isNotEmpty() }) {
            val match = current.listFiles()?.firstOrNull { it.name.equals(segment, ignoreCase = true) }
            if (match != null) {
                resolved += match.name
                current = match
            } else {
                resolved += segment
                current = File(current, segment)
            }
        }
        return if (resolved.isEmpty()) relPath else resolved.joinToString("/")
    }

    private fun splitStorageVolume(path: String): Triple<String, String, File>? = when {
        path.startsWith("/storage/emulated/0/") ->
            Triple("primary", path.removePrefix("/storage/emulated/0/"), File("/storage/emulated/0"))
        path.startsWith("/storage/") -> {
            val rest = path.removePrefix("/storage/")
            val slash = rest.indexOf('/')
            if (slash <= 0) null
            else {
                val vol = rest.substring(0, slash)
                Triple(vol, rest.substring(slash + 1), File("/storage/$vol"))
            }
        }
        else -> null
    }

    /**
     * Builds a SAF tree-scoped document URI (e.g. .../tree/primary%3ARoms/document/primary%3ARoms%2Fps2%2Fgame.chd)
     * matching the folder permission style used by NetherSX2/AetherSX2 and DuckStation.
     */
    fun buildExternalTreeDocumentUri(file: File): Uri? {
        val (volume, rawRelPath, volumeRoot) = splitStorageVolume(file.absolutePath) ?: return null
        val relPath = resolveExactCaseRelativePath(volumeRoot, rawRelPath)
        val topFolderEnd = relPath.indexOf('/')
        if (topFolderEnd <= 0) return null
        val treeId = "$volume:${relPath.substring(0, topFolderEnd)}"
        val docId = "$volume:$relPath"
        return Uri.parse(
            "content://com.android.externalstorage.documents/tree/${Uri.encode(treeId)}/document/${Uri.encode(docId)}"
        )
    }

    /**
     * Fallback ExternalStorageProvider SAF document URI if FileProvider cannot wrap a file.
     */
    private fun buildExternalDocumentUri(file: File): Uri? {
        val (volume, rawRelPath, volumeRoot) = splitStorageVolume(file.absolutePath) ?: return null
        val relPath = resolveExactCaseRelativePath(volumeRoot, rawRelPath)
        val docId = "$volume:$relPath"
        return Uri.parse("content://com.android.externalstorage.documents/document/${Uri.encode(docId)}")
    }

    private fun buildGenericViewIntent(pkg: String, romFile: File, contentUri: Uri?): Intent {
        val uri = contentUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setPackage(pkg)
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Flexible Intent builder for user-defined future emulators from linuxthor_custom.json.
     * Supports arbitrary Activity components, ROM path extras, SAF URI extras, or RetroArch cores.
     */
    private fun buildCustomIntent(
        context: Context,
        pkg: String,
        option: EmulatorOption,
        romFile: File,
        targetUri: Uri?
    ): Intent {
        if (!option.retroArchCore.isNullOrBlank()) {
            return buildRetroArchIntent(context, pkg, option, romFile)
        }
        val action = option.intentAction?.takeIf { it.isNotBlank() } ?: Intent.ACTION_VIEW
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(action).apply {
            if (!option.activityClass.isNullOrBlank()) {
                component = ComponentName(pkg, option.activityClass)
            } else {
                setPackage(pkg)
            }
            if (!option.romExtraKey.isNullOrBlank()) {
                putExtra(option.romExtraKey, romFile.absolutePath)
            }
            if (!option.uriExtraKey.isNullOrBlank()) {
                putExtra(option.uriExtraKey, uri.toString())
            }
            // Attach URI as Intent data when using ACTION_VIEW (or when no explicit extra key was provided)
            if (action == Intent.ACTION_VIEW || (option.romExtraKey.isNullOrBlank() && option.uriExtraKey.isNullOrBlank())) {
                setDataAndType(uri, "*/*")
            }
            option.extraParams.forEach { (k, v) ->
                putExtra(k, v)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun tryStartActivity(
        context: Context,
        intent: Intent,
        targetPkg: String,
        contentUri: Uri?
    ): Boolean {
        return try {
            if (contentUri != null) {
                context.grantUriPermission(
                    targetPkg,
                    contentUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                // Attach ClipData so Android propagates read URI permission even when the
                // target emulator reads the URI from a String extra (e.g. AutoStartFile/bootPath/uri).
                if (intent.clipData == null) {
                    intent.clipData = ClipData.newRawUri("rom", contentUri)
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // Always target the primary 6" top display even when launched via touch on the bottom screen
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
            try {
                context.startActivity(intent, options.toBundle())
            } catch (_: Exception) {
                context.startActivity(intent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private val historyJson = Json { ignoreUnknownKeys = true }

    /**
     * Locates RetroArch's builtin content history playlist on shared storage.
     * RetroArch appends/updates this file only when a core successfully boots a ROM.
     */
    fun findRetroArchHistoryFile(): File? {
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
        val candidates = listOf(
            File("$extRoot/RetroArch/playlists/builtin/content_history.lpl"),
            File("$extRoot/RetroArch/content_history.lpl"),
            File("/storage/emulated/0/RetroArch/playlists/builtin/content_history.lpl"),
            File("/storage/emulated/0/RetroArch/content_history.lpl")
        )
        return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 0L }
    }

    /**
     * Parses RetroArch JSON playlist entries (content_history.lpl) into lightweight records.
     */
    fun parseRetroArchHistory(jsonContent: String, maxEntries: Int = 50): List<RetroArchHistoryEntry> {
        if (jsonContent.isBlank()) return emptyList()
        return runCatching {
            val root = historyJson.parseToJsonElement(jsonContent).jsonObject
            val items = root["items"]?.jsonArray ?: return emptyList()
            items.take(maxEntries).mapNotNull { el ->
                val obj = el.jsonObject
                val path = obj["path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val corePath = obj["core_path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val coreName = obj["core_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (path.isEmpty() && corePath.isEmpty()) null
                else RetroArchHistoryEntry(romPath = path, corePath = corePath, coreName = coreName)
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Captures a lightweight snapshot of RetroArch's content history before/after launch.
     */
    fun snapshotRetroArchHistory(historyFile: File? = findRetroArchHistoryFile()): RetroArchHistorySnapshot {
        if (historyFile == null || !historyFile.exists() || !historyFile.isFile) {
            return RetroArchHistorySnapshot(
                filePath = null,
                lastModifiedMs = 0L,
                fileLength = 0L,
                topEntry = null
            )
        }
        val top = runCatching {
            // Only read the first ~64 KB; the most recent item is always at index 0
            val text = historyFile.readText()
            parseRetroArchHistory(text, maxEntries = 1).firstOrNull()
        }.getOrNull()
        return RetroArchHistorySnapshot(
            filePath = historyFile.absolutePath,
            lastModifiedMs = historyFile.lastModified(),
            fileLength = historyFile.length(),
            topEntry = top
        )
    }

    /**
     * Returns true when RetroArch updated content_history.lpl with the launched ROM and core,
     * confirming the core existed and booted the game.
     */
    fun didRetroArchLaunchSucceed(
        before: RetroArchHistorySnapshot,
        after: RetroArchHistorySnapshot,
        romFileName: String,
        expectedCoreFile: String?
    ): Boolean {
        val top = after.topEntry ?: return false
        val historyUpdated = after.filePath != before.filePath ||
            after.lastModifiedMs > before.lastModifiedMs ||
            after.fileLength != before.fileLength ||
            after.topEntry != before.topEntry
        if (!historyUpdated) return false

        val normalizedRom = romFileName.lowercase()
        val romMatches = top.romPath.lowercase().endsWith(normalizedRom)
        if (!romMatches) return false

        val core = expectedCoreFile?.takeIf { it.isNotBlank() }?.lowercase() ?: return true
        return top.corePath.lowercase().endsWith(core)
    }

    /**
     * Returns lowercase libretro core filenames (e.g. "fbneo_libretro_android.so") that have
     * already booted successfully on this device according to RetroArch's history.
     */
    fun findVerifiedRetroArchCores(historyFile: File? = findRetroArchHistoryFile()): Set<String> {
        if (historyFile == null || !historyFile.exists() || !historyFile.isFile) return emptySet()
        val entries = runCatching {
            parseRetroArchHistory(historyFile.readText(), maxEntries = 100)
        }.getOrDefault(emptyList())
        return entries.mapNotNull { entry ->
            entry.corePath.substringAfterLast('/').trim().lowercase().takeIf { it.endsWith(".so") }
        }.toSet()
    }
}
