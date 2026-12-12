package com.linuxthor.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Result of syncing artwork for a single game.
 */
enum class ArtworkSyncOutcome {
    ALREADY_CACHED,
    DOWNLOADED,
    NOT_FOUND
}

/**
 * In-memory index of available artwork paths inside a Libretro thumbnails repository,
 * enabling fast normalized and word-order-insensitive title matching with minimal network requests.
 */
class PlatformArtIndex(
    val repoName: String,
    val exactMap: Map<String, String>,
    val normalizedMap: Map<String, List<String>>,
    val tokenMap: Map<String, List<String>>
) {
    /**
     * Resolves ordered candidate relative paths (e.g. "Named_Boxarts/Super Mario 64 (USA).png")
     * for a given ROM file name and clean title.
     */
    fun findBestMatchPaths(
        fileName: String,
        cleanTitle: String,
        overrideFullName: String? = null
    ): List<String> {
        val ordered = LinkedHashSet<String>()

        fun addCandidates(paths: List<String>?) {
            if (paths.isNullOrEmpty()) return
            ordered.addAll(sortByPreferredRegion(paths).take(3))
        }

        if (!overrideFullName.isNullOrBlank()) {
            val sanitizedOverride = RomScanner.sanitizeForLibretro(overrideFullName).lowercase()
            exactMap[sanitizedOverride]?.let { ordered += it }
            val normOverride = ArtworkRepository.normalizeForMatch(overrideFullName)
            if (normOverride.isNotBlank()) {
                addCandidates(normalizedMap[normOverride])
                addCandidates(tokenMap[ArtworkRepository.tokenKey(normOverride)])
            }
        }

        val rawBase = fileName.substringBeforeLast('.', fileName)
        exactMap[RomScanner.sanitizeForLibretro(rawBase).lowercase()]?.let { ordered += it }
        exactMap[RomScanner.sanitizeForLibretro(cleanTitle).lowercase()]?.let { ordered += it }

        val normClean = ArtworkRepository.normalizeForMatch(cleanTitle)
        if (normClean.isNotBlank()) {
            addCandidates(normalizedMap[normClean])
            addCandidates(tokenMap[ArtworkRepository.tokenKey(normClean)])
        }

        val normRaw = ArtworkRepository.normalizeForMatch(rawBase)
        if (normRaw.isNotBlank() && normRaw != normClean) {
            addCandidates(normalizedMap[normRaw])
            addCandidates(tokenMap[ArtworkRepository.tokenKey(normRaw)])
        }

        // Strip hack/edition suffixes (e.g. "A Link to the Past Redux" -> "a link to the past")
        val strippedHack = ArtworkRepository.stripHackSuffixes(normClean)
        if (strippedHack.isNotBlank() && strippedHack != normClean) {
            addCandidates(normalizedMap[strippedHack])
            addCandidates(tokenMap[ArtworkRepository.tokenKey(strippedHack)])
        }

        // Prefix & contained-title fallback for subtitles or ROM hacks (e.g. "a link to the past" inside "legend of zelda a link to the past")
        val lookupKey = strippedHack.ifBlank { normClean }
        if (ordered.isEmpty() && lookupKey.length >= 6) {
            val prefixMatch = normalizedMap.entries
                .filter { (key, _) -> key.startsWith("$lookupKey ") || lookupKey.startsWith("$key ") }
                .minByOrNull { it.key.length }
            if (prefixMatch != null) {
                addCandidates(prefixMatch.value)
            }
        }
        if (ordered.isEmpty() && lookupKey.length >= 8) {
            val containedMatch = normalizedMap.entries
                .filter { (key, _) -> " $lookupKey" in " $key " || (key.length >= 8 && " $key" in " $lookupKey ") }
                .minByOrNull { it.key.length }
            if (containedMatch != null) {
                addCandidates(containedMatch.value)
            }
        }

        return ordered.take(4).toList()
    }

    /**
     * Convenience wrapper returning the top single match (used by tests and callers).
     */
    fun findBestMatchPath(
        fileName: String,
        cleanTitle: String,
        overrideFullName: String? = null
    ): String? = findBestMatchPaths(fileName, cleanTitle, overrideFullName).firstOrNull()

    private fun sortByPreferredRegion(paths: List<String>): List<String> {
        if (paths.size <= 1) return paths
        return paths.sortedBy { path ->
            val typeRank = when {
                path.startsWith("Named_Boxarts/") -> 0
                path.startsWith("Named_Titles/") -> 10
                else -> 20
            }
            val regionRank = when {
                "(USA)" in path && "(Beta)" !in path && "(Sample)" !in path && "(Proto)" !in path -> 0
                "(World)" in path -> 1
                "(USA, Europe)" in path -> 2
                "(Europe)" in path && "(Beta)" !in path -> 3
                "(USA)" in path -> 4
                "(Japan)" in path -> 5
                else -> 6
            }
            typeRank + regionRank
        }
    }
}

/**
 * Fetches box art asynchronously in the background from free Libretro Thumbnails
 * and caches downloaded PNGs locally so browsing works offline without blocking play.
 */
class ArtworkRepository(context: Context) {

    private val cacheDir = File(context.cacheDir, "boxart").apply { mkdirs() }
    private val indexDir = File(context.cacheDir, "boxart_index").apply { mkdirs() }

    // Bounded LRU in-memory cache so bulk syncing 1,500+ games never exhausts RAM
    private val memoryCache: MutableMap<String, Bitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
                return size > MAX_MEMORY_BITMAPS
            }
        }
    )
    private val missedKeys = ConcurrentHashMap.newKeySet<String>()
    private val indexCache = ConcurrentHashMap<String, PlatformArtIndex>()

    private val json = Json { ignoreUnknownKeys = true }

    fun hasCachedArtwork(game: GameItem): Boolean {
        val file = cacheFileFor(game)
        return file.exists() && file.length() > 0L
    }

    fun getCachedBitmap(game: GameItem): Bitmap? {
        memoryCache[game.id]?.let { return it }
        val file = cacheFileFor(game)
        if (file.exists() && file.length() > 0L) {
            val bmp = decodeScaledFile(file)
            if (bmp != null) {
                memoryCache[game.id] = bmp
                return bmp
            }
        }
        return null
    }

    /**
     * Loads cached artwork or downloads it for immediate UI display.
     */
    suspend fun loadOrFetch(game: GameItem): Bitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(game)?.let { return@withContext it }
        if (game.id in missedKeys) return@withContext null

        val platform = PlatformRegistry.findById(game.platformId) ?: return@withContext null
        val index = indexCache[platform.libretroSystemName]
        val outcome = fetchAndSaveToDisk(game, platform, index)
        if (outcome == ArtworkSyncOutcome.DOWNLOADED || outcome == ArtworkSyncOutcome.ALREADY_CACHED) {
            return@withContext getCachedBitmap(game)
        }
        missedKeys.add(game.id)
        null
    }

    /**
     * Fetches and caches a PlatformArtIndex (GitHub directory listing for Named_Boxarts + optional Named_Snaps).
     * Persists the filename list on disk for 7 days so subsequent syncs require zero GitHub API calls.
     */
    suspend fun loadPlatformIndex(platform: PlatformSpec): PlatformArtIndex? = withContext(Dispatchers.IO) {
        val systemName = platform.libretroSystemName
        indexCache[systemName]?.let { return@withContext it }

        val repoName = systemName.replace(' ', '_')
        // v2 index includes Named_Boxarts + Named_Titles + Named_Snaps fallbacks
        val diskFile = File(indexDir, "${repoName}_v2.txt")
        val maxAgeMs = 7L * 24L * 60L * 60L * 1000L

        val relativePaths: List<String> = if (
            diskFile.exists() &&
            diskFile.length() > 0L &&
            (System.currentTimeMillis() - diskFile.lastModified()) < maxAgeMs
        ) {
            runCatching { diskFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
        } else {
            val fetched = fetchRepoArtworkPaths(repoName, includeFallbacks = true)
            if (fetched.isNotEmpty()) {
                runCatching { diskFile.writeText(fetched.joinToString("\n")) }
            }
            fetched
        }

        if (relativePaths.isEmpty()) return@withContext null
        val built = buildIndex(repoName, relativePaths)
        indexCache[systemName] = built
        built
    }

    /**
     * Bulk-sync helper: downloads artwork directly to disk cache without decoding full bitmaps into RAM.
     */
    suspend fun syncGameToDisk(
        game: GameItem,
        platform: PlatformSpec,
        index: PlatformArtIndex?,
        forceRetryMissed: Boolean = true
    ): ArtworkSyncOutcome = withContext(Dispatchers.IO) {
        if (hasCachedArtwork(game)) return@withContext ArtworkSyncOutcome.ALREADY_CACHED
        if (!forceRetryMissed && game.id in missedKeys) return@withContext ArtworkSyncOutcome.NOT_FOUND

        val outcome = fetchAndSaveToDisk(game, platform, index)
        if (outcome == ArtworkSyncOutcome.DOWNLOADED) {
            missedKeys.remove(game.id)
        } else {
            missedKeys.add(game.id)
        }
        outcome
    }

    fun clearMissedCache() {
        missedKeys.clear()
    }

    /**
     * Releases decoded bitmaps from RAM while keeping cached PNG files on disk.
     */
    fun clearMemoryCache() {
        memoryCache.clear()
    }

    fun clearCache() {
        memoryCache.clear()
        missedKeys.clear()
        indexCache.clear()
        cacheDir.listFiles()?.forEach { it.delete() }
        indexDir.listFiles()?.forEach { it.delete() }
    }

    private fun fetchAndSaveToDisk(
        game: GameItem,
        platform: PlatformSpec,
        index: PlatformArtIndex?
    ): ArtworkSyncOutcome {
        if (hasCachedArtwork(game)) return ArtworkSyncOutcome.ALREADY_CACHED

        val targetFile = cacheFileFor(game)

        // 0. Check local artwork folders next to the ROM (e.g. images/, boxart/, media/)
        val localArt = findLocalArtworkFile(game)
        if (localArt != null) {
            val copied = runCatching {
                val bytes = localArt.readBytes()
                if (isValidImage(bytes)) {
                    targetFile.writeBytes(bytes)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (copied) return ArtworkSyncOutcome.DOWNLOADED
        }

        val urls = LinkedHashSet<String>()
        val mameFullName = if (platform.id == "mame") {
            MameNameCatalog.resolveFullName(game.fileName)
        } else {
            null
        }

        // 1. Prefer high-accuracy matches from repository index (with multiple region fallbacks)
        if (index != null) {
            val matchedRelPaths = index.findBestMatchPaths(
                fileName = game.fileName,
                cleanTitle = game.cleanTitle,
                overrideFullName = mameFullName
            )
            for (matchedRelPath in matchedRelPaths) {
                val folder = matchedRelPath.substringBefore('/')
                val file = matchedRelPath.substringAfter('/')
                urls += "$RAW_GITHUB_BASE/${index.repoName}/master/$folder/${encodeUrlSegment(file)}"
            }
            // Also try Named_Snaps for the top match if boxart URL fails
            matchedRelPaths.firstOrNull()?.let { first ->
                if (first.startsWith("Named_Boxarts/")) {
                    val file = first.substringAfter('/')
                    urls += "$RAW_GITHUB_BASE/${index.repoName}/master/Named_Snaps/${encodeUrlSegment(file)}"
                }
            }
        }

        // 2. Fallback to standard candidate guesses if index was unavailable or had no match
        if (urls.isEmpty()) {
            if (!mameFullName.isNullOrBlank()) {
                val repoName = platform.libretroSystemName.replace(' ', '_')
                val sanitized = RomScanner.sanitizeForLibretro(mameFullName)
                urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Boxarts/${encodeUrlSegment(sanitized)}.png"
                urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Snaps/${encodeUrlSegment(sanitized)}.png"
            }
            urls += buildCandidateUrls(platform.libretroSystemName, game.fileName, game.cleanTitle)
        }

        for (urlStr in urls) {
            val bytes = downloadBytesWithRetry(urlStr) ?: continue
            if (!isValidImage(bytes)) continue
            val saved = runCatching {
                targetFile.writeBytes(bytes)
                true
            }.getOrDefault(false)
            if (saved) return ArtworkSyncOutcome.DOWNLOADED
        }
        return ArtworkSyncOutcome.NOT_FOUND
    }

    private fun findLocalArtworkFile(game: GameItem): File? {
        val romFile = File(game.filePath)
        val parentDir = romFile.parentFile ?: return null
        val baseName = romFile.nameWithoutExtension
        val candidateDirs = listOf(
            File(parentDir, "images"),
            File(parentDir, "boxart"),
            File(parentDir, "artwork"),
            File(parentDir, "media/covers"),
            File(parentDir, "media/box2dfront")
        )
        val candidateNames = linkedSetOf(baseName, game.cleanTitle, "$baseName-image")
        val exts = listOf("png", "jpg", "jpeg", "webp")
        for (dir in candidateDirs) {
            if (!dir.isDirectory) continue
            for (name in candidateNames) {
                for (ext in exts) {
                    val f = File(dir, "$name.$ext")
                    if (f.isFile && f.length() > 0L) return f
                }
            }
        }
        return null
    }

    private fun fetchRepoArtworkPaths(repoName: String, includeFallbacks: Boolean): List<String> {
        val rootBody = downloadText("https://api.github.com/repos/libretro-thumbnails/$repoName/git/trees/master")
            ?: return emptyList()

        val rootTree = runCatching {
            json.parseToJsonElement(rootBody).jsonObject["tree"]?.jsonArray
        }.getOrNull() ?: return emptyList()

        val targetDirs = if (includeFallbacks) {
            listOf("Named_Boxarts", "Named_Titles", "Named_Snaps")
        } else {
            listOf("Named_Boxarts")
        }
        val results = mutableListOf<String>()

        for (dirName in targetDirs) {
            val dirSha = rootTree.firstOrNull { entry ->
                entry.jsonObject["path"]?.jsonPrimitive?.content == dirName
            }?.jsonObject?.get("sha")?.jsonPrimitive?.content ?: continue

            val dirBody = downloadText("https://api.github.com/repos/libretro-thumbnails/$repoName/git/trees/$dirSha")
                ?: continue
            val entries = runCatching {
                json.parseToJsonElement(dirBody).jsonObject["tree"]?.jsonArray
            }.getOrNull() ?: continue

            for (item in entries) {
                val filePath = item.jsonObject["path"]?.jsonPrimitive?.content ?: continue
                if (filePath.endsWith(".png", ignoreCase = true)) {
                    results += "$dirName/$filePath"
                }
            }
        }
        return results
    }

    private fun cacheFileFor(game: GameItem): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(game.id.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(cacheDir, "$digest.png")
    }

    private fun downloadText(urlString: String): String? {
        val bytes = downloadBytesWithRetry(urlString, acceptJson = true) ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    /**
     * Downloads bytes with one automatic retry on transient network/5xx/429 errors
     * while immediately skipping clean HTTP 404 responses.
     */
    private fun downloadBytesWithRetry(urlString: String, acceptJson: Boolean = false): ByteArray? {
        for (attempt in 0..1) {
            var conn: HttpURLConnection? = null
            var shouldRetry = false
            try {
                conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 10000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LinuxThor/1.0")
                    if (acceptJson) {
                        setRequestProperty("Accept", "application/vnd.github+json")
                    }
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_OK) {
                    return conn.inputStream.use { it.readBytes() }
                } else if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return null
                } else if (code == 429 || code >= 500) {
                    shouldRetry = true
                } else {
                    return null
                }
            } catch (_: Exception) {
                shouldRetry = true
            } finally {
                conn?.disconnect()
            }
            if (!shouldRetry || attempt == 1) return null
            runCatching { Thread.sleep(350L) }
        }
        return null
    }

    private fun isValidImage(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    private fun decodeScaledFile(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 640 || bounds.outHeight / sampleSize > 640) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    companion object {
        private const val RAW_GITHUB_BASE = "https://raw.githubusercontent.com/libretro-thumbnails"
        private const val MAX_MEMORY_BITMAPS = 60

        private val PARENS_OR_BRACKETS = Regex("""[\(\[].*?[\)\]]""")
        private val TRAILING_ARTICLE = Regex(""",\s*(the|a|an)\b""")
        private val LEADING_ARTICLE = Regex("""^(the|a|an)\s+""")
        private val NON_ALNUM = Regex("""[^a-z0-9]+""")
        private val STOP_WORDS = setOf("the", "a", "an", "and", "of")
        private val HACK_SUFFIX_WORDS = setOf(
            "redux", "plus", "hack", "patched", "translated", "translation",
            "english", "msu1", "msu", "improved", "enhanced", "remastered", "rebalanced", "dx"
        )

        /** Strips trailing ROM-hack / edition words so hacks inherit the original game's boxart. */
        fun stripHackSuffixes(normalized: String): String {
            if (normalized.isBlank()) return ""
            val words = normalized.split(' ').filter { it.isNotBlank() }.toMutableList()
            while (words.size > 1 && (words.last() in HACK_SUFFIX_WORDS || words.last().matches(Regex("v[0-9]+")))) {
                words.removeAt(words.lastIndex)
            }
            return words.joinToString(" ")
        }

        /**
         * Normalizes game titles for fuzzy matching across Libretro naming conventions:
         * - Strips trailing/leading articles ("A Bug's Life" == "Bug's Life, A", "The Wind Waker" == "Wind Waker, The")
         * - Treats "&" and "_" identically ("Game & Watch" == "Game _ Watch")
         * - Removes apostrophes ("Bug's" == "Bugs", "Aerofighter's" == "Aerofighters")
         */
        fun normalizeForMatch(rawTitle: String): String {
            var s = rawTitle
            if (s.endsWith(".png", ignoreCase = true) ||
                s.endsWith(".zip", ignoreCase = true) ||
                s.endsWith(".7z", ignoreCase = true) ||
                s.endsWith(".chd", ignoreCase = true) ||
                s.endsWith(".rvz", ignoreCase = true) ||
                s.endsWith(".z64", ignoreCase = true) ||
                s.endsWith(".n64", ignoreCase = true) ||
                s.endsWith(".v64", ignoreCase = true) ||
                s.endsWith(".nds", ignoreCase = true) ||
                s.endsWith(".3ds", ignoreCase = true) ||
                s.endsWith(".nes", ignoreCase = true) ||
                s.endsWith(".sfc", ignoreCase = true) ||
                s.endsWith(".smc", ignoreCase = true) ||
                s.endsWith(".gba", ignoreCase = true) ||
                s.endsWith(".gbc", ignoreCase = true) ||
                s.endsWith(".iso", ignoreCase = true)
            ) {
                s = s.substringBeforeLast('.', s)
            }
            s = PARENS_OR_BRACKETS.replace(s, " ")
            s = s.lowercase()
            s = TRAILING_ARTICLE.replace(s, " ")
            s = s.replace("'", "").replace("’", "")
            s = NON_ALNUM.replace(s, " ").trim()
            s = LEADING_ARTICLE.replace(s, "").trim()
            return s
        }

        /**
         * Produces a word-order-insensitive key so titles like "007 - GoldenEye"
         * match "GoldenEye 007" and "Legend of Zelda - The Minish Cap" matches
         * "Legend of Zelda, The - The Minish Cap".
         */
        fun tokenKey(normalized: String): String {
            if (normalized.isBlank()) return ""
            val tokens = normalized.split(' ').filter { it.isNotBlank() }
            val filtered = tokens.filterNot { it in STOP_WORDS }
            val effective = if (filtered.size >= 2) filtered else tokens
            return effective.sorted().joinToString(" ")
        }

        /**
         * Builds a fast lookup index from a list of "Named_Boxarts/<Name>.png" entries.
         */
        fun buildIndex(repoName: String, relativePaths: List<String>): PlatformArtIndex {
            val exactMap = HashMap<String, String>(relativePaths.size)
            val normalizedMap = HashMap<String, MutableList<String>>(relativePaths.size)
            val tokenMap = HashMap<String, MutableList<String>>(relativePaths.size)

            for (relPath in relativePaths) {
                val fileName = relPath.substringAfter('/')
                val baseNoExt = fileName.substringBeforeLast('.', fileName)
                val exactKey = baseNoExt.lowercase()
                if (!exactMap.containsKey(exactKey) || relPath.startsWith("Named_Boxarts/")) {
                    exactMap[exactKey] = relPath
                }

                val normKey = normalizeForMatch(baseNoExt)
                if (normKey.isNotBlank()) {
                    normalizedMap.getOrPut(normKey) { mutableListOf() }.add(relPath)
                    val tKey = tokenKey(normKey)
                    if (tKey.isNotBlank()) {
                        tokenMap.getOrPut(tKey) { mutableListOf() }.add(relPath)
                    }
                }
            }
            return PlatformArtIndex(repoName, exactMap, normalizedMap, tokenMap)
        }

        /**
         * Generates ordered candidate thumbnail URLs for a game on the official
         * libretro-thumbnails GitHub repositories (no API key or rate limit).
         */
        fun buildCandidateUrls(
            libretroSystemName: String,
            fileName: String,
            cleanTitle: String
        ): List<String> {
            val repoName = libretroSystemName.replace(' ', '_')
            val rawBase = fileName.substringBeforeLast('.', fileName)
            val candidates = linkedSetOf(
                RomScanner.sanitizeForLibretro(rawBase),
                RomScanner.sanitizeForLibretro("$cleanTitle (USA)"),
                RomScanner.sanitizeForLibretro("$cleanTitle (USA, Europe)"),
                RomScanner.sanitizeForLibretro("$cleanTitle (Europe)"),
                RomScanner.sanitizeForLibretro("$cleanTitle (World)"),
                RomScanner.sanitizeForLibretro("$cleanTitle (USA, Canada)"),
                RomScanner.sanitizeForLibretro(cleanTitle)
            )
            val urls = mutableListOf<String>()
            for (name in candidates.filter { it.isNotBlank() }) {
                urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Boxarts/${encodeUrlSegment(name)}.png"
            }
            // Fallback to Named_Snaps if boxart is missing (common for MAME / homebrew / 3DS)
            urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Snaps/${encodeUrlSegment(RomScanner.sanitizeForLibretro(rawBase))}.png"
            urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Snaps/${encodeUrlSegment(RomScanner.sanitizeForLibretro("$cleanTitle (USA)"))}.png"
            urls += "$RAW_GITHUB_BASE/$repoName/master/Named_Snaps/${encodeUrlSegment(RomScanner.sanitizeForLibretro(cleanTitle))}.png"
            return urls.distinct()
        }

        private fun encodeUrlSegment(segment: String): String {
            return URLEncoder.encode(segment, "UTF-8")
                .replace("+", "%20")
                .replace("%28", "(")
                .replace("%29", ")")
                .replace("%2C", ",")
                .replace("%27", "'")
        }
    }
}
