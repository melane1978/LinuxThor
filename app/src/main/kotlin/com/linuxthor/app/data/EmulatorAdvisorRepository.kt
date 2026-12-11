package com.linuxthor.app.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class CommunityPick(
    val platformId: String,
    val recommendedId: String = "",
    val displayName: String = "",
    val packageNames: List<String> = emptyList(),
    val githubRepo: String = "",
    val reason: String = "",
    val thorTip: String = "",
    val source: String = "",
    val downloadUrl: String = ""
) {
    /**
     * Converts a remote community pick into a runnable EmulatorOption so brand-new
     * emulators added to docs/emulator_picks.json appear under their platform automatically.
     */
    fun toEmulatorOption(): EmulatorOption = EmulatorOption(
        id = recommendedId.trim().ifBlank { "community_${platformId.trim().lowercase()}" },
        displayName = displayName.trim().ifBlank { recommendedId.trim() },
        packageNames = packageNames.map { it.trim() }.filter { it.isNotEmpty() },
        launchMode = EmulatorLaunchMode.GENERIC_VIEW,
        isRecommended = true,
        recommendationReason = reason.trim().takeIf { it.isNotEmpty() },
        downloadUrl = downloadUrl.trim().takeIf { it.startsWith("https://", ignoreCase = true) },
        githubRepo = githubRepo.trim().takeIf { it.isNotEmpty() }
    )
}

@Serializable
data class CommunityPicksFeed(
    val updated: String = "",
    val sources: String = "",
    val picks: List<CommunityPick> = emptyList()
)

@Serializable
data class GitHubReleaseSnapshot(
    val repo: String,
    val latestTag: String,
    val publishedDate: String = "",
    val htmlUrl: String = "",
    val apkUrl: String? = null,
    val apkFileName: String? = null,
    val fetchedAtMs: Long = 0L
)

@Serializable
data class EmulatorAdvisorCache(
    val feedUpdated: String = "",
    val feedSources: String = "",
    val checkedAtMs: Long = 0L,
    val picksByPlatform: Map<String, CommunityPick> = emptyMap(),
    val releasesByRepo: Map<String, GitHubReleaseSnapshot> = emptyMap()
)

data class AdvisorSyncResult(
    val cache: EmulatorAdvisorCache,
    val communitySynced: Boolean,
    val githubSyncedCount: Int,
    val rateLimited: Boolean
)

/**
 * Fetches and caches live online emulator intelligence:
 * 1) Community consensus picks JSON hosted in the LinuxThor GitHub repo (updatable without APK rebuilds).
 * 2) Live GitHub release tags and publish dates for standalone emulators to show active development.
 */
object EmulatorAdvisorRepository {

    const val COMMUNITY_PICKS_URL =
        "https://raw.githubusercontent.com/melane1978/LinuxThor/main/docs/emulator_picks.json"
    private const val CACHE_FILE_NAME = "emulator_advisor_cache.json"
    private const val GITHUB_CACHE_TTL_MS = 12L * 60L * 60L * 1000L // 12 hours

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadCache(cacheDir: File): EmulatorAdvisorCache {
        val file = File(cacheDir, CACHE_FILE_NAME)
        if (!file.exists() || !file.isFile) return EmulatorAdvisorCache()
        return runCatching {
            json.decodeFromString(EmulatorAdvisorCache.serializer(), file.readText())
        }.getOrDefault(EmulatorAdvisorCache())
    }

    fun saveCache(cacheDir: File, cache: EmulatorAdvisorCache) {
        runCatching {
            cacheDir.mkdirs()
            File(cacheDir, CACHE_FILE_NAME).writeText(json.encodeToString(cache))
        }
    }

    /**
     * Parses a remote community picks JSON document.
     */
    fun parseCommunityFeed(jsonText: String): CommunityPicksFeed? =
        runCatching {
            json.decodeFromString(CommunityPicksFeed.serializer(), jsonText)
        }.getOrNull()

    /**
     * Parses either a single GitHub release object (/releases/latest) or a 1-element array (/releases?per_page=1).
     */
    fun parseGitHubReleaseJson(
        repo: String,
        jsonText: String,
        nowMs: Long = System.currentTimeMillis()
    ): GitHubReleaseSnapshot? {
        return runCatching {
            val element = json.parseToJsonElement(jsonText)
            val obj: JsonObject = when (element) {
                is JsonObject -> element
                is JsonArray -> element.firstOrNull() as? JsonObject ?: return null
                else -> return null
            }
            val rawTag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val fallbackName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val tag = rawTag.ifBlank { fallbackName }
            if (tag.isBlank()) return null

            val publishedRaw = obj["published_at"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val publishedDate = publishedRaw.take(10) // YYYY-MM-DD
            val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
                .orEmpty()
                .ifBlank { "https://github.com/$repo/releases" }

            val bestApk = selectBestAndroidApkAsset(obj["assets"]?.jsonArray)

            GitHubReleaseSnapshot(
                repo = repo,
                latestTag = tag,
                publishedDate = publishedDate,
                htmlUrl = htmlUrl,
                apkUrl = bestApk?.first,
                apkFileName = bestApk?.second,
                fetchedAtMs = nowMs
            )
        }.getOrNull()
    }

    /**
     * Selects the best arm64/universal Android APK asset from a GitHub release's assets array.
     */
    private fun selectBestAndroidApkAsset(assets: JsonArray?): Pair<String, String>? {
        if (assets == null || assets.isEmpty()) return null
        val candidates = assets.mapNotNull { elem ->
            val asset = elem as? JsonObject ?: return@mapNotNull null
            val name = asset["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) return@mapNotNull null
            val lower = name.lowercase()
            var score = 0
            if ("arm64" in lower || "aarch64" in lower || "v8a" in lower) score += 30
            if ("universal" in lower || "android" in lower) score += 15
            if ("release" in lower || "vanilla" in lower || "standard" in lower) score += 10
            if ("debug" in lower || "unsigned" in lower || "symbols" in lower) score -= 25
            if ("x86" in lower || "armeabi-v7a" in lower || "32bit" in lower) score -= 40
            Triple(score, url, name)
        }
        val winner = candidates.maxByOrNull { it.first } ?: return null
        return winner.second to winner.third
    }

    /**
     * Merges a remote community pick onto a platform: if the pick introduces a brand-new
     * emulator ID not already in PlatformRegistry, appends it at the top (after user-custom entries)
     * so it appears under the platform with Best badge and download/install option.
     */
    fun mergeCommunityPick(spec: PlatformSpec, pick: CommunityPick?): PlatformSpec {
        if (pick == null || pick.recommendedId.isBlank()) return spec
        val alreadyExists = spec.emulators.any { it.id.equals(pick.recommendedId, ignoreCase = true) }
        if (alreadyExists) return spec
        if (pick.displayName.isBlank()) return spec

        val customEmus = spec.emulators.filter { it.isCustom }
        val builtInEmus = spec.emulators.filterNot { it.isCustom }.map { it.copy(isRecommended = false) }
        return spec.copy(emulators = customEmus + listOf(pick.toEmulatorOption()) + builtInEmus)
    }

    /**
     * Compares an installed Android versionName against a GitHub release tag.
     * Returns true only when numeric version segments clearly indicate a newer remote release.
     */
    fun isRemoteReleaseNewer(installedVersion: String?, remoteTag: String?): Boolean {
        val localNums = extractVersionNumbers(installedVersion)
        val remoteNums = extractVersionNumbers(remoteTag)
        if (localNums.isEmpty() || remoteNums.isEmpty()) return false

        // Guard against incomparable schemes (e.g. YYYYMMDD build date vs semver 1.x)
        val localLooksLikeDate = localNums[0] >= 20200101L
        val remoteLooksLikeDate = remoteNums[0] >= 20200101L
        if (localLooksLikeDate != remoteLooksLikeDate) return false

        val maxLen = maxOf(localNums.size, remoteNums.size)
        for (i in 0 until maxLen) {
            val l = localNums.getOrElse(i) { 0L }
            val r = remoteNums.getOrElse(i) { 0L }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private val versionSegmentRegex = Regex("\\d+(?:\\.\\d+)*")

    private fun extractVersionNumbers(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        val match = versionSegmentRegex.find(raw.trim()) ?: return emptyList()
        return match.value.split('.').mapNotNull { it.toLongOrNull() }
    }

    /**
     * Refreshes community picks and live GitHub release activity for the given platforms.
     */
    fun refreshOnline(
        cacheDir: File,
        platforms: List<PlatformSpec>,
        forceRefresh: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): AdvisorSyncResult {
        val existing = loadCache(cacheDir)
        var picksByPlatform = existing.picksByPlatform
        var feedUpdated = existing.feedUpdated
        var feedSources = existing.feedSources
        var communitySynced = false

        // 1) Fetch remote community picks JSON
        val feedResponse = httpGet(COMMUNITY_PICKS_URL, isGitHubApi = false)
        if (feedResponse.code in 200..299 && feedResponse.body != null) {
            val parsed = parseCommunityFeed(feedResponse.body)
            if (parsed != null && parsed.picks.isNotEmpty()) {
                picksByPlatform = parsed.picks.associateBy { it.platformId.trim().lowercase() }
                feedUpdated = parsed.updated
                feedSources = parsed.sources
                communitySynced = true
            }
        }

        // 2) Fetch live GitHub latest release per unique repo on displayed platforms (including remote picks)
        val updatedReleases = existing.releasesByRepo.toMutableMap()
        val enrichedPlatforms = platforms.map { spec ->
            mergeCommunityPick(spec, picksByPlatform[spec.id.lowercase()])
        }
        val uniqueRepos = enrichedPlatforms
            .flatMap { it.emulators }
            .mapNotNull { it.githubRepo?.trim()?.takeIf { r -> r.isNotEmpty() } }
            .distinct()

        var githubSyncedCount = 0
        var rateLimited = false

        for (repo in uniqueRepos) {
            val cached = updatedReleases[repo]
            if (!forceRefresh && cached != null && (nowMs - cached.fetchedAtMs) < GITHUB_CACHE_TTL_MS) {
                continue
            }
            if (rateLimited) break

            val latestResp = httpGet("https://api.github.com/repos/$repo/releases/latest", isGitHubApi = true)
            if (latestResp.code == 403 || latestResp.code == 429) {
                rateLimited = true
                break
            }

            var snapshot = if (latestResp.code in 200..299 && latestResp.body != null) {
                parseGitHubReleaseJson(repo, latestResp.body, nowMs)
            } else {
                null
            }

            // Fall back to /releases?per_page=1 for repos that only publish pre-releases (e.g. Cemu, RPCSX)
            if (snapshot == null && latestResp.code == 404) {
                val listResp = httpGet("https://api.github.com/repos/$repo/releases?per_page=1", isGitHubApi = true)
                if (listResp.code == 403 || listResp.code == 429) {
                    rateLimited = true
                    break
                }
                if (listResp.code in 200..299 && listResp.body != null) {
                    snapshot = parseGitHubReleaseJson(repo, listResp.body, nowMs)
                }
            }

            if (snapshot != null) {
                updatedReleases[repo] = snapshot
                githubSyncedCount++
            }
        }

        val merged = EmulatorAdvisorCache(
            feedUpdated = feedUpdated,
            feedSources = feedSources,
            checkedAtMs = if (communitySynced || githubSyncedCount > 0) nowMs else existing.checkedAtMs,
            picksByPlatform = picksByPlatform,
            releasesByRepo = updatedReleases
        )
        saveCache(cacheDir, merged)

        return AdvisorSyncResult(
            cache = merged,
            communitySynced = communitySynced,
            githubSyncedCount = githubSyncedCount,
            rateLimited = rateLimited
        )
    }

    private data class HttpResponse(val code: Int, val body: String?)

    private fun httpGet(url: String, isGitHubApi: Boolean): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "LinuxThor-Android")
                if (isGitHubApi) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
            HttpResponse(code, body)
        } catch (_: Exception) {
            HttpResponse(-1, null)
        } finally {
            conn?.disconnect()
        }
    }
}
