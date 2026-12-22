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

    // Top-level utility folders under ROMs/ that should not be auto-registered as game platforms
    private val ignoredRootFolderNames = ignoredSubdirectoryNames + setOf(
        "themes", "theme", "android", "lost+found", "firmware", "keys",
        "backup", "backups", "temp", "tmp", "trash", "recycle", "docs",
        // Common standalone emulator data folders (Azahar/Citra, Eden/Yuzu, Dolphin, etc.)
        "gpu_drivers", "drivers", "driver", "turnip",
        "nand", "sdmc", "sysdata", "amiibo", "dump", "load",
        "mods", "mod", "patches", "patch", "updates", "dlc",
        "play_time", "screen_layouts", "shader_cache", "pipeline_cache",
        "custom_textures", "icons", "user", "data"
    )

    // Non-game file extensions excluded when scanning auto-discovered custom folders
    private val nonGameExtensions = setOf(
        "txt", "nfo", "md", "pdf", "doc", "docx",
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "ico",
        "mp4", "mkv", "avi", "webm", "mp3", "ogg", "wav", "flac",
        "xml", "json", "yaml", "yml", "cfg", "ini", "conf", "log",
        "sav", "srm", "state", "mcr", "eep", "fla", "rtc", "sra",
        "dat", "db", "sqlite", "bak", "tmp", "part", "crdownload",
        "ds_store", "url", "lnk", "sh", "bat", "py"
    )

    private val discoveredPaletteHex = longArrayOf(
        0xFF38BDF8, 0xFF22C55E, 0xFFF97316, 0xFFA855F7,
        0xFFEC4899, 0xFF14B8A6, 0xFFFACC15, 0xFF6366F1
    )

    private val nonSlugCharsRegex = Regex("[^a-z0-9]+")
    private val folderWordSplitRegex = Regex("[_\\-\\s]+")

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
            val matchesExtension = if (platform.extensions.isEmpty()) {
                ext.isNotBlank() && ext !in nonGameExtensions
            } else {
                ext in platform.extensions
            }
            if (!matchesExtension) continue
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
     * Discovers unknown game subfolders directly under the configured ROM root directories
     * so newly created console/game folders appear automatically without editing JSON configs.
     */
    fun discoverUnknownFolderPlatforms(
        rootPaths: List<String>,
        existingPlatforms: List<PlatformSpec> = PlatformRegistry.platforms
    ): List<PlatformSpec> {
        val knownAliases = HashSet<String>()
        val knownIds = HashSet<String>()
        for (spec in existingPlatforms) {
            knownIds += spec.id.lowercase()
            knownAliases += spec.id.lowercase()
            for (alias in spec.folderAliases) {
                knownAliases += alias.lowercase()
            }
        }

        val discovered = mutableListOf<PlatformSpec>()
        for (rootPath in rootPaths) {
            val rootDir = File(rootPath)
            if (!rootDir.exists() || !rootDir.isDirectory) continue

            val subdirs = rootDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?: continue

            for (sub in subdirs) {
                val rawName = sub.name.trim()
                val lower = rawName.lowercase()
                if (lower.isBlank() || lower in ignoredRootFolderNames || lower in knownAliases) {
                    continue
                }

                val slug = lower
                    .replace(nonSlugCharsRegex, "_")
                    .trim('_')
                    .ifBlank { continue }
                if (slug in knownIds) continue

                knownIds += slug
                knownAliases += lower

                val displayFull = formatDiscoveredFolderTitle(rawName)
                val shortLabel = formatDiscoveredShortName(rawName, slug)
                val color = discoveredPaletteHex[Math.floorMod(slug.hashCode(), discoveredPaletteHex.size)]

                discovered += PlatformSpec(
                    id = slug,
                    shortName = shortLabel,
                    fullName = displayFull,
                    folderAliases = listOf(lower),
                    extensions = emptySet(),
                    accentColorHex = color,
                    libretroSystemName = displayFull,
                    emulators = emptyList()
                )
            }
        }
        return discovered
    }

    private fun formatDiscoveredFolderTitle(rawName: String): String {
        val hasUppercase = rawName.any { it.isUpperCase() }
        val words = rawName.split(folderWordSplitRegex).filter { it.isNotBlank() }
        if (words.isEmpty()) return rawName
        return words.joinToString(" ") { word ->
            if (hasUppercase) {
                word
            } else if (word.length <= 3 && word.all { it.isLetterOrDigit() }) {
                word.uppercase()
            } else {
                word.replaceFirstChar { it.uppercase() }
            }
        }
    }

    private fun formatDiscoveredShortName(rawName: String, slug: String): String {
        val compact = rawName.replace(folderWordSplitRegex, "").uppercase()
        val base = compact.ifBlank { slug.uppercase() }
        return if (base.length <= 8) base else base.take(8)
    }

    /**
     * Computes a fast metadata-only fingerprint of all folders and game files under [rootPaths]
     * so the launcher can detect newly added folders or ROMs on resume without reading file contents.
     */
    fun computeLibraryFingerprint(rootPaths: List<String>): Long {
        var hash = 1125899906842597L // FNV-style 64-bit seed
        fun mix(value: Long) {
            hash = (hash * 31L) + value
        }
        fun mixString(text: String) {
            for (ch in text) {
                hash = (hash * 31L) + ch.code.toLong()
            }
            mix(0xFFL)
        }

        val visitedDirs = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > MAX_SCAN_DEPTH + 1) return
            val canonical = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            if (!visitedDirs.add(canonical)) return

            val entries = dir.listFiles()
                ?.filter { !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?: return

            for (entry in entries) {
                val lower = entry.name.lowercase()
                if (entry.isDirectory) {
                    val ignored = if (depth == 0) {
                        lower in ignoredRootFolderNames
                    } else {
                        lower in ignoredSubdirectoryNames
                    }
                    if (ignored) continue
                    mixString("D:$lower")
                    mix(entry.lastModified())
                    walk(entry, depth + 1)
                } else if (entry.isFile && depth > 0) {
                    mixString("F:$lower")
                    mix(entry.length())
                    mix(entry.lastModified())
                }
            }
        }

        for (rootPath in rootPaths) {
            val rootDir = File(rootPath)
            mixString("R:${rootDir.absolutePath}")
            if (!rootDir.exists() || !rootDir.isDirectory) continue
            mix(rootDir.lastModified())
            walk(rootDir, depth = 0)
        }
        return hash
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
