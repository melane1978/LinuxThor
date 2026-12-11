package com.linuxthor.app.data

import java.io.File

/**
 * Scans configured ROM directories across internal storage and removable SD cards.
 */
object RomScanner {

    private const val MAX_SCAN_DEPTH = 4

    // Non-ROM emulator/media directories skipped during recursive subfolder traversal
    private val ignoredSubdirectoryNames = setOf(
        "savedata", "saves", "save", "states", "savestates", "ppsspp_state",
        "cheats", "textures", "plugins", "system", "cache", "bios",
        "media", "images", "videos", "artwork", "boxart", "screenshots",
        "logs", "log", "config", "shader", "shaders", "thumbnails", "overlays"
    )

    private val tagBracketRegex = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")
    private val multiSpaceRegex = Regex("\\s{2,}")

    /**
     * Detects common ROMs root directories on Android internal storage and microSD cards.
     */
    fun detectDefaultRomRoots(): List<String> {
        val candidates = mutableListOf<File>()
        val internal = File("/storage/emulated/0")
        candidates += File(internal, "ROMs")
        candidates += File(internal, "Roms")
        candidates += File(internal, "roms")

        // Also inspect mounted external SD cards under /storage/<VOLUME_ID>
        val storageRoot = File("/storage")
        storageRoot.listFiles()?.forEach { dir ->
            if (dir.isDirectory && dir.name != "emulated" && dir.name != "self") {
                candidates += File(dir, "ROMs")
                candidates += File(dir, "Roms")
                candidates += File(dir, "roms")
            }
        }

        val found = candidates
            .filter { it.exists() && it.isDirectory && it.canRead() }
            .distinctBy { file -> runCatching { file.canonicalPath.lowercase() }.getOrElse { file.absolutePath.lowercase() } }
            .map { file -> runCatching { file.canonicalPath }.getOrElse { file.absolutePath } }

        return if (found.isNotEmpty()) found else listOf("/storage/emulated/0/ROMs")
    }

    /**
     * Scans all configured root folders (including nested subfolders) and returns games grouped by platform ID.
     */
    fun scan(rootPaths: List<String>, hiddenIds: Set<String> = emptySet()): Map<String, List<GameItem>> {
        val grouped = LinkedHashMap<String, MutableList<GameItem>>()
        val seenPaths = HashSet<String>()
        val visitedDirs = HashSet<String>()

        for (rootPath in rootPaths) {
            val rootDir = File(rootPath)
            if (!rootDir.exists() || !rootDir.isDirectory) continue

            val subdirs = rootDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: continue
            for (sub in subdirs) {
                val platform = PlatformRegistry.findByFolderName(sub.name) ?: continue
                val bucket = grouped.getOrPut(platform.id) { mutableListOf() }

                scanPlatformDirectory(
                    dir = sub,
                    platform = platform,
                    depth = 0,
                    hiddenIds = hiddenIds,
                    seenPaths = seenPaths,
                    visitedDirs = visitedDirs,
                    bucket = bucket
                )
            }
        }

        // Sort games alphabetically inside each platform
        for (list in grouped.values) {
            list.sortBy { it.cleanTitle.lowercase() }
        }
        return grouped
    }

    /**
     * Recursively collects ROM files inside a platform folder up to MAX_SCAN_DEPTH,
     * skipping hidden entries, known emulator/media subdirectories, and symlink loops.
     */
    private fun scanPlatformDirectory(
        dir: File,
        platform: PlatformSpec,
        depth: Int,
        hiddenIds: Set<String>,
        seenPaths: MutableSet<String>,
        visitedDirs: MutableSet<String>,
        bucket: MutableList<GameItem>
    ) {
        if (depth > MAX_SCAN_DEPTH) return
        val canonicalDir = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
        if (!visitedDirs.add(canonicalDir)) return

        val entries = dir.listFiles() ?: return
        for (entry in entries) {
            if (entry.name.startsWith(".")) continue

            if (entry.isDirectory) {
                if (entry.name.lowercase() in ignoredSubdirectoryNames) continue
                scanPlatformDirectory(
                    dir = entry,
                    platform = platform,
                    depth = depth + 1,
                    hiddenIds = hiddenIds,
                    seenPaths = seenPaths,
                    visitedDirs = visitedDirs,
                    bucket = bucket
                )
                continue
            }

            if (!entry.isFile) continue
            val ext = entry.extension.lowercase()
            if (ext !in platform.extensions) continue
            val path = entry.absolutePath
            if (!seenPaths.add(path)) continue

            val gameId = "${platform.id}::$path"
            if (gameId in hiddenIds) continue

            val displayTitle = if (platform.id == "mame") {
                MameNameCatalog.resolveCleanTitle(entry.name) ?: cleanTitle(entry.name)
            } else {
                cleanTitle(entry.name)
            }

            bucket += GameItem(
                id = gameId,
                platformId = platform.id,
                filePath = path,
                fileName = entry.name,
                cleanTitle = displayTitle,
                fileSizeBytes = entry.length()
            )
        }
    }

    /**
     * Produces a human-friendly title from ROM filenames like "Super Mario 64 (USA) [!].z64".
     */
    fun cleanTitle(fileName: String): String {
        val withoutExt = fileName.substringBeforeLast('.', fileName)
        val cleaned = withoutExt
            .replace(tagBracketRegex, "")
            .replace('_', ' ')
            .replace(multiSpaceRegex, " ")
            .trim()
        return cleaned.ifBlank { withoutExt }
    }

    /**
     * Formats a file name according to Libretro Thumbnails naming conventions.
     */
    fun sanitizeForLibretro(name: String): String {
        return name
            .replace('&', '_')
            .replace('*', '_')
            .replace('/', '_')
            .replace(':', '_')
            .replace('`', '_')
            .replace('<', '_')
            .replace('>', '_')
            .replace('?', '_')
            .replace('\\', '_')
            .replace('|', '_')
            .trim()
    }
}
