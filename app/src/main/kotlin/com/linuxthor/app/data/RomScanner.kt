package com.linuxthor.app.data

import java.io.File

/**
 * Scans configured ROM directories across internal storage and removable SD cards.
 */
object RomScanner {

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
            .map { it.absolutePath }

        return if (found.isNotEmpty()) found else listOf("/storage/emulated/0/ROMs")
    }

    /**
     * Scans all configured root folders and returns games grouped by platform ID.
     */
    fun scan(rootPaths: List<String>, hiddenIds: Set<String> = emptySet()): Map<String, List<GameItem>> {
        val grouped = LinkedHashMap<String, MutableList<GameItem>>()
        val seenPaths = HashSet<String>()

        for (rootPath in rootPaths) {
            val rootDir = File(rootPath)
            if (!rootDir.exists() || !rootDir.isDirectory) continue

            val subdirs = rootDir.listFiles()?.filter { it.isDirectory } ?: continue
            for (sub in subdirs) {
                val platform = PlatformRegistry.findByFolderName(sub.name) ?: continue
                val bucket = grouped.getOrPut(platform.id) { mutableListOf() }

                val files = sub.listFiles() ?: continue
                for (file in files) {
                    if (!file.isFile) continue
                    val ext = file.extension.lowercase()
                    if (ext !in platform.extensions) continue
                    val path = file.absolutePath
                    if (!seenPaths.add(path)) continue

                    val gameId = "${platform.id}::$path"
                    if (gameId in hiddenIds) continue

                    val displayTitle = if (platform.id == "mame") {
                        MameNameCatalog.resolveCleanTitle(file.name) ?: cleanTitle(file.name)
                    } else {
                        cleanTitle(file.name)
                    }

                    bucket += GameItem(
                        id = gameId,
                        platformId = platform.id,
                        filePath = path,
                        fileName = file.name,
                        cleanTitle = displayTitle,
                        fileSizeBytes = file.length()
                    )
                }
            }
        }

        // Sort games alphabetically inside each platform
        for (list in grouped.values) {
            list.sortBy { it.cleanTitle.lowercase() }
        }
        return grouped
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
