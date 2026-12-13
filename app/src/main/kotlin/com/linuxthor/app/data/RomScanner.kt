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
    private val REVISION_REGEX = Regex("""\(rev\s*([0-9]+)|\bv([0-9]+)\.""")

    /** Finds a child directory matching [targetName] case-insensitively, preserving exact disk casing. */
    internal fun findDirectoryExactCase(parent: File, targetName: String): File? {
        if (!parent.isDirectory) return null
        val listed = parent.listFiles()?.firstOrNull {
            it.isDirectory && it.name.equals(targetName, ignoreCase = true)
        }
        if (listed != null) return listed
        val direct = File(parent, targetName)
        return if (direct.isDirectory && direct.canRead()) direct else null
    }

    /**
     * Detects common ROMs root directories on Android internal storage and microSD cards,
     * preserving exact on-disk folder casing (critical for case-sensitive SAF permissions).
     */
    fun detectDefaultRomRoots(): List<String> {
        val rootsToCheck = mutableListOf(File("/storage/emulated/0"))

        // Also inspect mounted external SD cards under /storage/<VOLUME_ID>
        File("/storage").listFiles()?.forEach { dir ->
            if (dir.isDirectory && dir.name != "emulated" && dir.name != "self") {
                rootsToCheck += dir
            }
        }

        val found = rootsToCheck
            .mapNotNull { parent -> findDirectoryExactCase(parent, "ROMs") }
            .filter { it.canRead() }
            .distinctBy { it.absolutePath.lowercase() }
            .map { it.absolutePath }

        return if (found.isNotEmpty()) found else listOf("/storage/emulated/0/ROMs")
    }

    /**
     * Scans all configured root folders (including nested subfolders) and returns games grouped by platform ID.
     */
    fun scan(
        rootPaths: List<String>,
        hiddenIds: Set<String> = emptySet(),
        deduplicate: Boolean = true
    ): Map<String, List<GameItem>> {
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

        // Collapse duplicate ROM versions (e.g. .z64/.v64 or USA/Europe) keeping the best dump
        for ((platformId, list) in grouped) {
            val finalGames = if (deduplicate) deduplicateGames(list) else list
            finalGames.sortBy { it.cleanTitle.lowercase() }
            grouped[platformId] = finalGames
        }
        return grouped
    }

    /**
     * Groups ROMs with the same normalized title inside a platform and keeps the highest-quality copy.
     */
    fun deduplicateGames(games: List<GameItem>): MutableList<GameItem> {
        val byKey = LinkedHashMap<String, MutableList<GameItem>>()
        for (game in games) {
            val key = ArtworkRepository.normalizeForMatch(game.cleanTitle)
                .ifBlank { game.cleanTitle.lowercase().trim() }
            byKey.getOrPut(key) { mutableListOf() } += game
        }
        val winners = ArrayList<GameItem>(byKey.size)
        for (candidates in byKey.values) {
            if (candidates.size == 1) {
                winners += candidates[0]
            } else {
                winners += candidates.maxWith(
                    compareBy<GameItem> { scoreRomCandidate(it) }
                        .thenBy { it.fileName.lowercase() }
                )
            }
        }
        return winners
    }

    /** Scores ROM copies so verified dumps, preferred regions, newer revisions, and cleaner formats win. */
    private fun scoreRomCandidate(game: GameItem): Int {
        val lower = game.fileName.lowercase()
        var score = 0

        // Dump quality flags
        if ("[!]" in lower) score += 50
        if ("(beta" in lower || "(proto" in lower || "(sample" in lower || "(demo" in lower) score -= 50
        if ("[b" in lower || "[o" in lower || "[a" in lower) score -= 45
        if ("[h" in lower || "[t" in lower || "(pirate" in lower || "(unl" in lower) score -= 25

        // Region priority
        score += when {
            "(usa)" in lower || "(u)" in lower || "(us)" in lower -> 30
            "(world)" in lower || "(usa, europe)" in lower || "(ue)" in lower -> 26
            "(europe)" in lower || "(e)" in lower -> 20
            "(japan)" in lower || "(j)" in lower -> 10
            else -> 0
        }

        // Revision / version bonus
        val revMatch = REVISION_REGEX.find(lower)
        if (revMatch != null) {
            val revNum = revMatch.groupValues[1].toIntOrNull() ?: 1
            score += (revNum.coerceIn(1, 5) * 4)
        }

        // Preferred ROM formats (e.g. big-endian .z64 over byte-swapped .v64/.n64)
        score += when (lower.substringAfterLast('.', "")) {
            "z64", "chd", "rvz" -> 12
            "n64", "cso", "gcz" -> 6
            "v64", "iso", "bin" -> 2
            else -> 4
        }
        return score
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
     * Creates the ROM root and missing platform subfolders without duplicating existing alias folders.
     * Returns the count of newly created platform folders, or -1 if the root is not writable.
     */
    fun createPlatformFolders(
        rootPath: String,
        platforms: List<PlatformSpec> = PlatformRegistry.platforms
    ): Int {
        val rootDir = File(rootPath)
        if (!rootDir.exists() && !rootDir.mkdirs()) return -1
        if (!rootDir.isDirectory || !rootDir.canWrite()) return -1

        var created = 0
        for (platform in platforms) {
            val primaryName = platform.folderAliases.firstOrNull() ?: platform.id
            val alreadyExists = platform.folderAliases.any { alias ->
                File(rootDir, alias).isDirectory
            }
            if (!alreadyExists && File(rootDir, primaryName).mkdirs()) {
                created++
            }
        }
        return created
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
