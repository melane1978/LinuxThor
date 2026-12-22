package com.linuxthor.app

import com.linuxthor.app.data.ArtworkRepository
import com.linuxthor.app.data.PlatformRegistry
import com.linuxthor.app.data.RomScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class LinuxThorUnitTest {

    @Test
    fun cleanTitle_stripsRegionsAndBrackets() {
        assertEquals(
            "Super Mario 64",
            RomScanner.cleanTitle("Super Mario 64 (USA) [!].z64")
        )
        assertEquals(
            "Minecraft - New Nintendo 3DS Edition",
            RomScanner.cleanTitle("Minecraft - New Nintendo 3DS Edition (USA) (En,Ja,Fr,De).3ds")
        )
    }

    @Test
    fun platformRegistry_matchesCoreFoldersIncludingNd3dsAlias() {
        assertEquals("n3ds", PlatformRegistry.findByFolderName("n3ds")?.id)
        assertEquals("n3ds", PlatformRegistry.findByFolderName("nd3ds")?.id)
        assertEquals("nds", PlatformRegistry.findByFolderName("nds")?.id)
        assertEquals("gc", PlatformRegistry.findByFolderName("gc")?.id)
        assertEquals("ps2", PlatformRegistry.findByFolderName("ps2")?.id)
        assertEquals("psp", PlatformRegistry.findByFolderName("psp")?.id)
        assertEquals("megadrive", PlatformRegistry.findByFolderName("megadrive")?.id)
        assertTrue(PlatformRegistry.findById("n3ds")?.isDualScreen == true)
        assertTrue(PlatformRegistry.findById("nds")?.isDualScreen == true)
    }

    @Test
    fun romScanner_scansValidExtensionsAndRespectsHiddenIds() {
        val tempRoot = createTempDirectory("linuxthor_roms_test").toFile()
        try {
            val nd3dsDir = File(tempRoot, "nd3ds").apply { mkdirs() }
            val rom = File(nd3dsDir, "Minecraft (USA).3ds").apply { writeText("dummy") }
            File(nd3dsDir, "readme.txt").apply { writeText("ignore me") }

            val result = RomScanner.scan(listOf(tempRoot.absolutePath))
            val n3dsGames = result["n3ds"]
            assertNotNull(n3dsGames)
            assertEquals(1, n3dsGames!!.size)
            assertEquals("Minecraft", n3dsGames[0].cleanTitle)

            // Hidden filter should omit the game
            val hiddenResult = RomScanner.scan(
                listOf(tempRoot.absolutePath),
                hiddenIds = setOf("n3ds::${rom.absolutePath}")
            )
            assertTrue(hiddenResult["n3ds"].isNullOrEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun romScanner_scansNestedSubfoldersAndSkipsIgnoredDirectories() {
        val tempRoot = createTempDirectory("linuxthor_recursive_roms_test").toFile()
        try {
            val nesDir = File(tempRoot, "nes").apply { mkdirs() }
            File(nesDir, "Super Mario Bros. (USA).zip").writeText("rom")

            val hacksDir = File(nesDir, "Hacks").apply { mkdirs() }
            File(hacksDir, "Castlevania - The Holy Relics.zip").writeText("rom")

            val nestedDir = File(hacksDir, "Kaizo").apply { mkdirs() }
            File(nestedDir, "Kaizo Mario.nes").writeText("rom")

            // Ignored emulator/media and hidden directories must be skipped
            val savedataDir = File(nesDir, "SAVEDATA").apply { mkdirs() }
            File(savedataDir, "backup.zip").writeText("save")

            val hiddenDir = File(nesDir, ".trash").apply { mkdirs() }
            File(hiddenDir, "deleted.zip").writeText("trash")

            File(nesDir, ".hidden_file.nes").writeText("hidden")

            val result = RomScanner.scan(listOf(tempRoot.absolutePath))
            val titles = result["nes"].orEmpty().map { it.cleanTitle }

            assertEquals(
                listOf("Castlevania - The Holy Relics", "Kaizo Mario", "Super Mario Bros."),
                titles
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun artworkRepository_buildsEncodedLibretroUrls() {
        val urls = ArtworkRepository.buildCandidateUrls(
            libretroSystemName = "Nintendo - Nintendo 64",
            fileName = "Super Mario 64 (USA) [!].z64",
            cleanTitle = "Super Mario 64"
        )
        assertTrue(urls.any { it.endsWith("/Nintendo_-_Nintendo_64/master/Named_Boxarts/Super%20Mario%2064%20(USA).png") })
    }

    @Test
    fun artworkRepository_indexMatchesNormalizedTitlesAcrossRegions() {
        val index = ArtworkRepository.buildIndex(
            repoName = "Nintendo_-_GameCube",
            relativePaths = listOf(
                "Named_Boxarts/Legend of Zelda, The - The Wind Waker (USA).png",
                "Named_Boxarts/Legend of Zelda, The - The Wind Waker (Europe) (En,Fr,De,Es,It).png",
                "Named_Boxarts/Tekken 5 (USA).png"
            )
        )
        val zeldaMatch = index.findBestMatchPath(
            fileName = "The Legend of Zelda - The Wind Waker (Europe) (En,Fr,De,Es,It).rvz",
            cleanTitle = "The Legend of Zelda - The Wind Waker"
        )
        assertEquals("Named_Boxarts/Legend of Zelda, The - The Wind Waker (USA).png", zeldaMatch)

        val tekkenMatch = index.findBestMatchPath(
            fileName = "Tekken 5 (Europe, Australia).chd",
            cleanTitle = "Tekken 5"
        )
        assertEquals("Named_Boxarts/Tekken 5 (USA).png", tekkenMatch)
    }

    @Test
    fun mameNameCatalog_resolvesShortNameAndMatchesArtworkIndex() {
        com.linuxthor.app.data.MameNameCatalog.setForTesting(
            mapOf("airbustr" to "Air Buster: Trouble Specialty Raid Unit (World)")
        )
        assertEquals(
            "Air Buster: Trouble Specialty Raid Unit",
            com.linuxthor.app.data.MameNameCatalog.resolveCleanTitle("airbustr.zip")
        )
        val mameIndex = ArtworkRepository.buildIndex(
            repoName = "MAME",
            relativePaths = listOf(
                "Named_Snaps/Air Buster_ Trouble Specialty Raid Unit (World).png"
            )
        )
        val matched = mameIndex.findBestMatchPath(
            fileName = "airbustr.zip",
            cleanTitle = "Air Buster: Trouble Specialty Raid Unit",
            overrideFullName = com.linuxthor.app.data.MameNameCatalog.resolveFullName("airbustr.zip")
        )
        assertEquals("Named_Snaps/Air Buster_ Trouble Specialty Raid Unit (World).png", matched)
    }

    @Test
    fun artworkRepository_matchesArticlesAmpersandsAndWordOrder() {
        val index = ArtworkRepository.buildIndex(
            repoName = "Nintendo_-_Nintendo_64",
            relativePaths = listOf(
                "Named_Boxarts/Bug's Life, A (USA).png",
                "Named_Boxarts/Game _ Watch Gallery 2 (USA).png",
                "Named_Boxarts/GoldenEye 007 (USA).png",
                "Named_Boxarts/Batman Returns (USA) (Sample).png",
                "Named_Boxarts/Batman Returns (USA).png"
            )
        )
        assertEquals(
            "Named_Boxarts/Bug's Life, A (USA).png",
            index.findBestMatchPath("A Bug's Life (U) [!].z64", "A Bug's Life")
        )
        assertEquals(
            "Named_Boxarts/Game _ Watch Gallery 2 (USA).png",
            index.findBestMatchPath("Game & Watch Gallery 2.zip", "Game & Watch Gallery 2")
        )
        assertEquals(
            "Named_Boxarts/GoldenEye 007 (USA).png",
            index.findBestMatchPath("007 - GoldenEye.v64", "007 - GoldenEye")
        )
        assertEquals(
            "Named_Boxarts/Batman Returns (USA).png",
            index.findBestMatchPath("Batman Returns.zip", "Batman Returns")
        )
    }

    @Test
    fun customConfig_mergesFutureEmulatorsAndPlatforms() {
        val rawJson = """
            {
              "customEmulators": [
                {
                  "platformId": "ps3",
                  "id": "custom_rpcsx_next",
                  "displayName": "RPCSX Next (Custom)",
                  "packageName": "net.rpcsx.next",
                  "romExtraKey": "bootPath"
                }
              ],
              "customPlatforms": [
                {
                  "id": "vita",
                  "shortName": "VITA",
                  "fullName": "PlayStation Vita",
                  "folderAliases": ["vita", "psvita"],
                  "extensions": ["vpk", "zip"],
                  "emulators": [
                    {
                      "platformId": "vita",
                      "id": "vita3k",
                      "displayName": "Vita3K",
                      "packageName": "org.vita3k.emulator"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val cfg = com.linuxthor.app.data.CustomConfigRepository.parseJson(rawJson)
        PlatformRegistry.applyCustomConfig(cfg)
        try {
            val ps3 = PlatformRegistry.findById("ps3")
            assertNotNull(ps3)
            assertTrue(ps3!!.emulators.any { it.id == "custom_rpcsx_next" && it.isCustom })

            val vita = PlatformRegistry.findByFolderName("psvita")
            assertNotNull(vita)
            assertEquals("VITA", vita!!.shortName)
            assertEquals("org.vita3k.emulator", vita.emulators.first().packageNames.first())
        } finally {
            // Reset registry to clean built-in defaults for other tests
            PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
        }
    }

    @Test
    fun thorUiState_nowPlayingActivatesOnlyWhenTopScreenIsPaused() {
        val sampleGame = com.linuxthor.app.data.GameItem(
            id = "snes::/roms/snes/Super Metroid.sfc",
            platformId = "snes",
            filePath = "/roms/snes/Super Metroid.sfc",
            fileName = "Super Metroid.sfc",
            cleanTitle = "Super Metroid",
            fileSizeBytes = 3_145_728L
        )
        val session = com.linuxthor.app.state.ActiveGameSession(
            game = sampleGame,
            emulatorName = "RetroArch (Snes9x)",
            platformShortName = "SNES",
            platformAccentHex = 0xFFA855F7L
        )

        // While browsing launcher on top screen -> regular bottom menu
        val inLauncher = com.linuxthor.app.state.ThorUiState(
            topScreenResumed = true,
            activeGameSession = session
        )
        assertEquals(false, inLauncher.shouldShowNowPlaying)

        // When game launches and top screen pauses -> Now Playing companion activates
        val inGame = inLauncher.copy(topScreenResumed = false)
        assertTrue(inGame.shouldShowNowPlaying)

        // If user taps "Menu" button during gameplay -> temporarily show bottom Pods menu
        val menuOverride = inGame.copy(showBottomMenuDuringGame = true)
        assertEquals(false, menuOverride.shouldShowNowPlaying)

        // If user disables Now Playing in Settings -> keep bottom Pods menu
        val disabled = inGame.copy(
            settings = inGame.settings.copy(nowPlayingBottomScreen = false)
        )
        assertEquals(false, disabled.shouldShowNowPlaying)
    }

    @Test
    fun appUpdater_comparesSemanticVersionsAccurately() {
        assertTrue(com.linuxthor.app.launcher.AppUpdater.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(com.linuxthor.app.launcher.AppUpdater.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(com.linuxthor.app.launcher.AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertEquals(false, com.linuxthor.app.launcher.AppUpdater.isNewerVersion("v1.2.0", "1.2.0"))
        assertEquals(false, com.linuxthor.app.launcher.AppUpdater.isNewerVersion("v1.1.0", "1.2.0"))
    }

    @Test
    fun thorUiState_orderedDesktopAppsNavigatesBeyondTopFive() {
        val apps = (1..8).map { i ->
            com.linuxthor.app.data.InstalledAppInfo(
                packageName = "com.example.app$i",
                label = "App $i",
                isPriority = false
            )
        }
        val state = com.linuxthor.app.state.ThorUiState(
            installedApps = apps,
            settings = com.linuxthor.app.data.UserSettings(
                pinnedAppPackages = listOf("com.example.app7", "com.example.app2")
            ),
            selectedAppIndex = 6
        )

        // Pinned apps appear first so indices 0..4 stay aligned with the Top 5 dock
        assertEquals(8, state.orderedDesktopApps.size)
        assertEquals("com.example.app7", state.orderedDesktopApps[0].packageName)
        assertEquals("com.example.app2", state.orderedDesktopApps[1].packageName)
        assertEquals(state.orderedDesktopApps.take(5), state.topDesktopApps)

        // Selecting index 6 resolves to the 7th app in the full grid, not clamped to Top 5
        assertEquals("com.example.app6", state.selectedDesktopApp?.packageName)
    }

    @Test
    fun thorUiState_emulatorListIncludesNewlyBoundPlatformWithoutRoms() {
        val tempFallback = createTempDirectory("linuxthor_custom_fallback").toFile()
        try {
            val customEntry = com.linuxthor.app.data.CustomEmulatorConfig(
                platformId = "ps3",
                id = "custom_org_example_ps3emu",
                displayName = "ExamplePS3 (Custom)",
                packageName = "org.example.ps3emu"
            )
            // Persist via fallback directory even when external ROM root does not exist
            val updated = com.linuxthor.app.data.CustomConfigRepository.addOrUpdateEmulator(
                romRoots = emptyList(),
                entry = customEntry,
                fallbackDir = tempFallback
            )
            PlatformRegistry.applyCustomConfig(updated)

            // User only has SNES ROMs, no PS3 ROMs yet
            val snesGame = com.linuxthor.app.data.GameItem(
                id = "snes::/roms/snes/Super Metroid.sfc",
                platformId = "snes",
                filePath = "/roms/snes/Super Metroid.sfc",
                fileName = "Super Metroid.sfc",
                cleanTitle = "Super Metroid",
                fileSizeBytes = 1024L
            )
            val state = com.linuxthor.app.state.ThorUiState(
                gamesByPlatform = mapOf("snes" to listOf(snesGame)),
                settings = com.linuxthor.app.data.UserSettings(
                    platformEmulatorOverrides = mapOf("ps3" to customEntry.id)
                )
            )

            val emuPlatforms = state.emulatorListPlatforms()
            assertTrue(emuPlatforms.any { it.id == "ps3" })
            assertTrue(emuPlatforms.any { it.id == "snes" })
            val ps3Spec = emuPlatforms.first { it.id == "ps3" }
            assertTrue(ps3Spec.emulators.any { it.id == customEntry.id && it.isCustom })

            // Reloading from fallback preserves the bound emulator
            val reloaded = com.linuxthor.app.data.CustomConfigRepository.load(
                romRoots = emptyList(),
                fallbackDir = tempFallback
            )
            assertEquals(1, reloaded.customEmulators.size)
            assertEquals(customEntry.id, reloaded.customEmulators.first().id)
        } finally {
            PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
            tempFallback.deleteRecursively()
        }
    }

    @Test
    fun platformRegistry_everyBuiltInPlatformHasRecommendedEmulatorWithReasonAndUrl() {
        PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
        for (spec in PlatformRegistry.platforms) {
            val recommended = spec.emulators.filter { it.isRecommended }
            assertEquals("Platform ${spec.id} should have exactly 1 recommended emulator", 1, recommended.size)
            val top = recommended.first()
            assertTrue("Missing reason for ${spec.id}", !top.recommendationReason.isNullOrBlank())
            assertTrue("Missing downloadUrl for ${spec.id}", !top.downloadUrl.isNullOrBlank())
            assertEquals(top.id, spec.recommendedEmulator()?.id)
        }
    }

    @Test
    fun platformSpec_bestInstalledEmulatorPrefersRecommendedOverCustomAndFallsBack() {
        PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
        val baseNds = PlatformRegistry.findById("nds")!!
        val customEmu = com.linuxthor.app.data.EmulatorOption(
            id = "custom_ds",
            displayName = "Custom DS",
            packageNames = listOf("com.example.customds"),
            isCustom = true
        )
        val specWithCustomFirst = baseNds.copy(emulators = listOf(customEmu) + baseNds.emulators)

        // When both custom and recommended (melonDS) are installed, prefer recommended
        val bestWhenRecInstalled = specWithCustomFirst.bestInstalledEmulator { emu ->
            emu.id == "custom_ds" || emu.id == "melonds"
        }
        assertEquals("melonds", bestWhenRecInstalled?.id)

        // When recommended is missing, fall back to installed alternative
        val bestWhenRecMissing = specWithCustomFirst.bestInstalledEmulator { emu ->
            emu.id == "drastic"
        }
        assertEquals("drastic", bestWhenRecMissing?.id)
    }

    @Test
    fun emulatorAdvisor_parsesCommunityFeedGitHubReleasesAndBuildsCommunityUrls() {
        val sampleFeed = """
            {
              "updated": "2026-12-11",
              "sources": "EmuGen Wiki • r/EmulationOnAndroid",
              "picks": [
                {
                  "platformId": "n3ds",
                  "recommendedId": "azahar",
                  "displayName": "Azahar (Dual Screen)",
                  "reason": "Active dual-screen 3DS emulator",
                  "thorTip": "Use Vulkan backend",
                  "source": "EmuGen Wiki",
                  "downloadUrl": "https://github.com/azahar-emu/azahar/releases"
                }
              ]
            }
        """.trimIndent()

        val feed = com.linuxthor.app.data.EmulatorAdvisorRepository.parseCommunityFeed(sampleFeed)
        assertNotNull(feed)
        assertEquals("2026-12-11", feed!!.updated)
        assertEquals(1, feed.picks.size)
        assertEquals("azahar", feed.picks.first().recommendedId)

        // Single release object (/releases/latest)
        val latestObj = """{"tag_name":"2121.2","published_at":"2026-12-01T14:30:00Z","html_url":"https://github.com/azahar-emu/azahar/releases/tag/2121.2"}"""
        val snap1 = com.linuxthor.app.data.EmulatorAdvisorRepository.parseGitHubReleaseJson("azahar-emu/azahar", latestObj, nowMs = 1000L)
        assertNotNull(snap1)
        assertEquals("2121.2", snap1!!.latestTag)
        assertEquals("2026-12-01", snap1.publishedDate)

        // Prerelease array fallback (/releases?per_page=1)
        val preArray = """[{"tag_name":"v0.2-beta","published_at":"2026-11-28T09:00:00Z","html_url":"https://github.com/SSimco/Cemu/releases/tag/v0.2-beta"}]"""
        val snap2 = com.linuxthor.app.data.EmulatorAdvisorRepository.parseGitHubReleaseJson("SSimco/Cemu", preArray, nowMs = 2000L)
        assertNotNull(snap2)
        assertEquals("v0.2-beta", snap2!!.latestTag)
        assertEquals("2026-11-28", snap2.publishedDate)

        // Disk cache round-trip
        val tempCache = createTempDirectory("linuxthor_advisor_cache_test").toFile()
        try {
            val cache = com.linuxthor.app.data.EmulatorAdvisorCache(
                feedUpdated = feed.updated,
                feedSources = feed.sources,
                checkedAtMs = 3000L,
                picksByPlatform = feed.picks.associateBy { it.platformId },
                releasesByRepo = mapOf("azahar-emu/azahar" to snap1)
            )
            com.linuxthor.app.data.EmulatorAdvisorRepository.saveCache(tempCache, cache)
            val reloaded = com.linuxthor.app.data.EmulatorAdvisorRepository.loadCache(tempCache)
            assertEquals("2026-12-11", reloaded.feedUpdated)
            assertEquals("2121.2", reloaded.releasesByRepo["azahar-emu/azahar"]?.latestTag)
        } finally {
            tempCache.deleteRecursively()
        }

        // Verify Wiki & Reddit URLs on built-in platforms
        PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
        val n3ds = PlatformRegistry.findById("n3ds")!!
        assertTrue(n3ds.emuGenWikiUrl().contains("Nintendo_3DS_emulators"))
        assertTrue(n3ds.redditSearchUrl().contains("r/EmulationOnAndroid/search"))
    }

    @Test
    fun emulatorAdvisor_selectsArm64ApkMergesNewRemotePickAndComparesVersions() {
        val repo = com.linuxthor.app.data.EmulatorAdvisorRepository

        // GitHub asset selection should prefer arm64 release APK over x86/debug/zip
        val releaseWithAssets = """
            {
              "tag_name": "2128.0",
              "published_at": "2026-12-10T10:00:00Z",
              "html_url": "https://github.com/azahar-emu/azahar/releases/tag/2128.0",
              "assets": [
                {"name": "azahar-2128.0-windows.zip", "browser_download_url": "https://example.com/win.zip"},
                {"name": "azahar-2128.0-x86_64.apk", "browser_download_url": "https://example.com/x86.apk"},
                {"name": "azahar-2128.0-arm64-debug.apk", "browser_download_url": "https://example.com/debug.apk"},
                {"name": "azahar-2128.0-arm64-release.apk", "browser_download_url": "https://example.com/arm64.apk"}
              ]
            }
        """.trimIndent()
        val snap = repo.parseGitHubReleaseJson("azahar-emu/azahar", releaseWithAssets, nowMs = 5000L)
        assertNotNull(snap)
        assertEquals("https://example.com/arm64.apk", snap!!.apkUrl)
        assertEquals("azahar-2128.0-arm64-release.apk", snap.apkFileName)

        // Version comparison
        assertTrue(repo.isRemoteReleaseNewer("2127.1-vanilla", "2128.0"))
        assertTrue(repo.isRemoteReleaseNewer("1.9.3", "v1.10.0"))
        assertEquals(false, repo.isRemoteReleaseNewer("2127.1-vanilla", "2127.1"))
        assertEquals(false, repo.isRemoteReleaseNewer("2128.0", "2127.1"))
        assertEquals(false, repo.isRemoteReleaseNewer("1.2.0", "20261210"))

        // Dynamic injection of a brand-new online-recommended emulator
        PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
        val basePs3 = PlatformRegistry.findById("ps3")!!
        val brandNewPick = com.linuxthor.app.data.CommunityPick(
            platformId = "ps3",
            recommendedId = "ps3_nextgen",
            displayName = "NextGen PS3",
            packageNames = listOf("org.nextgen.ps3"),
            githubRepo = "nextgen/ps3-android",
            reason = "New community #1",
            downloadUrl = "https://github.com/nextgen/ps3-android/releases"
        )
        val merged = repo.mergeCommunityPick(basePs3, brandNewPick)
        assertEquals("ps3_nextgen", merged.emulators.first().id)
        assertTrue(merged.emulators.first().isRecommended)
        assertEquals("org.nextgen.ps3", merged.emulators.first().packageNames.first())
    }

    @Test
    fun appUpdater_validatesHttpsAndTrustedGitHubApkDomains() {
        val updater = com.linuxthor.app.launcher.AppUpdater
        assertTrue(updater.isSafeHttpsUrl("https://github.com/melane1978/LinuxThor/releases"))
        assertEquals(false, updater.isSafeHttpsUrl("http://github.com/melane1978/LinuxThor"))
        assertEquals(false, updater.isSafeHttpsUrl("file:///etc/passwd"))
        assertEquals(false, updater.isSafeHttpsUrl("javascript:alert(1)"))

        assertTrue(updater.isTrustedApkDownloadUrl("https://github.com/azahar-emu/azahar/releases/download/2127.1/azahar.apk"))
        assertTrue(updater.isTrustedApkDownloadUrl("https://objects.githubusercontent.com/some-asset.apk"))
        assertEquals(false, updater.isTrustedApkDownloadUrl("https://evil.example.com/fake.apk"))
        assertEquals(false, updater.isTrustedApkDownloadUrl("http://github.com/azahar.apk"))
    }

    @Test
    fun settingsStore_backupAndRestoreRoundTripsUserSettings() {
        val tempDir = createTempDirectory("linuxthor_backup_test").toFile()
        try {
            val original = com.linuxthor.app.data.UserSettings(
                romRootPaths = listOf("/storage/emulated/0/ROMs"),
                favoriteGameIds = setOf("nes::/roms/nes/Mario.zip", "snes::/roms/snes/Zelda.sfc"),
                pinnedAppPackages = listOf("dev.imranr.obtainium", "com.android.chrome"),
                platformEmulatorOverrides = mapOf("n3ds" to "azahar", "ps2" to "nethersx2")
            )
            val target = com.linuxthor.app.data.SettingsStore.resolveBackupTargetFile(
                romRoots = listOf(tempDir.absolutePath),
                fallbackDir = tempDir
            )
            val exported = com.linuxthor.app.data.SettingsStore.exportSettingsToFile(original, target)
            assertTrue(exported.isSuccess)
            assertTrue(target.exists())

            val imported = com.linuxthor.app.data.SettingsStore.importSettingsFromFile(target)
            assertTrue(imported.isSuccess)
            assertEquals(original.favoriteGameIds, imported.getOrThrow().favoriteGameIds)
            assertEquals(original.pinnedAppPackages, imported.getOrThrow().pinnedAppPackages)
            assertEquals(original.platformEmulatorOverrides, imported.getOrThrow().platformEmulatorOverrides)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun thorViewModel_availableLetterIndicesMapsBucketsAccurately() {
        val sampleGames = listOf("1942", "3D World", "Castlevania", "Contra", "Super Mario Bros.", "Zelda").mapIndexed { i, title ->
            com.linuxthor.app.data.GameItem(
                id = "nes::$i",
                platformId = "nes",
                filePath = "/roms/nes/$title.nes",
                fileName = "$title.nes",
                cleanTitle = title,
                fileSizeBytes = 1024L
            )
        }
        val buckets = com.linuxthor.app.state.ThorViewModel.availableLetterIndices(sampleGames)
        assertEquals(listOf('#' to 0, 'C' to 2, 'S' to 4, 'Z' to 5), buckets)
    }

    @Test
    fun emulatorLauncher_detectsZeroedCorruptedRomsAndAllowsValidHeadersAndIso() {
        val tempDir = createTempDirectory("linuxthor_rom_integrity_test").toFile()
        try {
            val zeroChd = File(tempDir, "broken.chd").apply { writeBytes(ByteArray(64)) }
            val validChd = File(tempDir, "valid.chd").apply { writeBytes("MComprHD12345678".toByteArray()) }
            val zeroIso = File(tempDir, "padded.iso").apply { writeBytes(ByteArray(64)) }
            val emptyZip = File(tempDir, "empty.zip").apply { writeBytes(ByteArray(0)) }
            val truncatedZip = File(tempDir, "truncated.zip").apply {
                writeBytes("PK\u0003\u0004partial_data_without_central_directory".toByteArray())
            }
            val validZip = File(tempDir, "valid.zip").apply {
                java.util.zip.ZipOutputStream(outputStream()).use { zos ->
                    zos.putNextEntry(java.util.zip.ZipEntry("game.rom"))
                    zos.write("ROMDATA".toByteArray())
                    zos.closeEntry()
                }
            }

            assertTrue(com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(zeroChd))
            assertTrue(com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(emptyZip))
            assertTrue(com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(truncatedZip))
            assertEquals(false, com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(validZip))
            assertEquals(false, com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(validChd))
            // ISO9660 files legitimately begin with zero padding
            assertEquals(false, com.linuxthor.app.launcher.EmulatorLauncher.looksCorruptedOrEmpty(zeroIso))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun emulatorLauncher_detectsRetroArchCoreSuccessAndVerifiedCores() {
        val tempDir = createTempDirectory("linuxthor_ra_history_test").toFile()
        try {
            val historyFile = File(tempDir, "content_history.lpl")
            historyFile.writeText(
                """
                {
                  "version": "1.5",
                  "items": [
                    {
                      "path": "/storage/emulated/0/Roms/snes/ActRaiser 2.zip",
                      "core_path": "/data/user/0/com.retroarch.aarch64/cores/snes9x_libretro_android.so",
                      "core_name": "Nintendo - SNES (Snes9x)"
                    },
                    {
                      "path": "/storage/emulated/0/Roms/mame/aliens.zip",
                      "core_path": "/data/user/0/com.retroarch.aarch64/cores/fbneo_libretro_android.so",
                      "core_name": "Arcade (FinalBurn Neo)"
                    }
                  ]
                }
                """.trimIndent()
            )

            val before = com.linuxthor.app.launcher.EmulatorLauncher.snapshotRetroArchHistory(historyFile)
            val verified = com.linuxthor.app.launcher.EmulatorLauncher.findVerifiedRetroArchCores(historyFile)
            assertTrue("snes9x_libretro_android.so" in verified)
            assertTrue("fbneo_libretro_android.so" in verified)
            assertEquals(false, "mamearcade_libretro_android.so" in verified)

            // Unchanged history after launching MAME Current -> missing/incompatible core detected
            val afterFailed = com.linuxthor.app.launcher.EmulatorLauncher.snapshotRetroArchHistory(historyFile)
            assertEquals(
                false,
                com.linuxthor.app.launcher.EmulatorLauncher.didRetroArchLaunchSucceed(
                    before = before,
                    after = afterFailed,
                    romFileName = "aliens.zip",
                    expectedCoreFile = "mamearcade_libretro_android.so"
                )
            )

            // Updated history with FinalBurn Neo at top -> confirmed successful boot
            historyFile.writeText(
                """
                {
                  "version": "1.5",
                  "items": [
                    {
                      "path": "/storage/emulated/0/Roms/mame/aliens.zip",
                      "core_path": "/data/user/0/com.retroarch.aarch64/cores/fbneo_libretro_android.so",
                      "core_name": "Arcade (FinalBurn Neo)"
                    }
                  ]
                }
                """.trimIndent()
            )
            historyFile.setLastModified(before.lastModifiedMs + 2_000L)
            val afterSuccess = com.linuxthor.app.launcher.EmulatorLauncher.snapshotRetroArchHistory(historyFile)
            assertTrue(
                com.linuxthor.app.launcher.EmulatorLauncher.didRetroArchLaunchSucceed(
                    before = before,
                    after = afterSuccess,
                    romFileName = "aliens.zip",
                    expectedCoreFile = "fbneo_libretro_android.so"
                )
            )
            // Mismatched core name must still fail
            assertEquals(
                false,
                com.linuxthor.app.launcher.EmulatorLauncher.didRetroArchLaunchSucceed(
                    before = before,
                    after = afterSuccess,
                    romFileName = "aliens.zip",
                    expectedCoreFile = "mamearcade_libretro_android.so"
                )
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun biosChecker_detectsMissingNeoGeoAndPsxBiosAndProvidesPlatformHints() {
        val tempDir = createTempDirectory("linuxthor_bios_test").toFile()
        try {
            val mameDir = File(tempDir, "mame").apply { mkdirs() }
            val raSystem = File(tempDir, "ra_system").apply { mkdirs() }
            val neoGeoFile = File(mameDir, "sonicwi2.zip").apply { writeBytes("PK\u0003\u0004test".toByteArray()) }
            val normalMameFile = File(mameDir, "aliens.zip").apply { writeBytes("PK\u0003\u0004test".toByteArray()) }

            val fbneo = PlatformRegistry.findById("mame")!!.emulators.first { it.id == "ra_fbneo" }
            val neoGeoGame = com.linuxthor.app.data.GameItem(
                id = "mame::${neoGeoFile.absolutePath}",
                platformId = "mame",
                filePath = neoGeoFile.absolutePath,
                fileName = neoGeoFile.name,
                cleanTitle = "Aero Fighters 2 / Sonic Wings 2",
                fileSizeBytes = neoGeoFile.length()
            )
            val aliensGame = com.linuxthor.app.data.GameItem(
                id = "mame::${normalMameFile.absolutePath}",
                platformId = "mame",
                filePath = normalMameFile.absolutePath,
                fileName = normalMameFile.name,
                cleanTitle = "Aliens",
                fileSizeBytes = normalMameFile.length()
            )

            // Non-Neo-Geo arcade game should not trigger Neo Geo BIOS warning
            assertEquals(null, com.linuxthor.app.data.BiosChecker.checkBeforeLaunch(aliensGame, fbneo, raSystem))

            // Neo Geo game without neogeo.zip should trigger Missing Neo Geo BIOS prompt
            val missing = com.linuxthor.app.data.BiosChecker.checkBeforeLaunch(neoGeoGame, fbneo, raSystem)
            assertNotNull(missing)
            assertTrue(missing!!.requiredFiles.contains("neogeo.zip"))

            // Adding neogeo.zip clears the warning
            File(mameDir, "neogeo.zip").writeBytes("PK\u0003\u0004bios".toByteArray())
            assertEquals(null, com.linuxthor.app.data.BiosChecker.checkBeforeLaunch(neoGeoGame, fbneo, raSystem))

            // Platform hints exist for emulator-managed platforms (PS2, Switch, 3DS, Wii U, PS3)
            assertNotNull(com.linuxthor.app.data.BiosChecker.biosHintForPlatform("ps2"))
            assertNotNull(com.linuxthor.app.data.BiosChecker.biosHintForPlatform("switch"))
            assertNotNull(com.linuxthor.app.data.BiosChecker.biosHintForPlatform("n3ds"))
            assertNotNull(com.linuxthor.app.data.BiosChecker.biosHintForPlatform("wiiu"))
            assertNotNull(com.linuxthor.app.data.BiosChecker.biosHintForPlatform("ps3"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun romScanner_deduplicateGamesKeepsBestDumpAndMergesVariants() {
        val games = listOf(
            com.linuxthor.app.data.GameItem("n64::1", "n64", "/roms/n64/A Bug's Life (U) [!].v64", "A Bug's Life (U) [!].v64", "A Bug's Life", 12L),
            com.linuxthor.app.data.GameItem("n64::2", "n64", "/roms/n64/A Bug's Life (U) [!].z64", "A Bug's Life (U) [!].z64", "A Bug's Life", 12L),
            com.linuxthor.app.data.GameItem("n64::3", "n64", "/roms/n64/All Star Tennis '99 (U) [!].z64", "All Star Tennis '99 (U) [!].z64", "All Star Tennis '99", 12L),
            com.linuxthor.app.data.GameItem("n64::4", "n64", "/roms/n64/All Star Tennis 99 (U) (!).n64", "All Star Tennis 99 (U) (!).n64", "All Star Tennis 99", 12L),
            com.linuxthor.app.data.GameItem("n64::5", "n64", "/roms/n64/A Bug's Life (Beta).z64", "A Bug's Life (Beta).z64", "A Bug's Life", 12L)
        )
        val deduped = RomScanner.deduplicateGames(games)
        assertEquals(2, deduped.size)
        assertTrue(deduped.any { it.fileName == "A Bug's Life (U) [!].z64" })
        assertTrue(deduped.any { it.fileName == "All Star Tennis '99 (U) [!].z64" })
    }

    @Test
    fun artworkIndex_matchesHackSuffixAndSubtitleWithTitleFallback() {
        val index = ArtworkRepository.buildIndex(
            repoName = "Nintendo_-_Super_Nintendo_Entertainment_System",
            relativePaths = listOf(
                "Named_Boxarts/Legend of Zelda, The - A Link to the Past (USA).png",
                "Named_Titles/Rare Hack Game (USA).png"
            )
        )
        val zeldaMatch = index.findBestMatchPath(
            fileName = "A Link to the Past Redux.zip",
            cleanTitle = "A Link to the Past Redux"
        )
        assertEquals("Named_Boxarts/Legend of Zelda, The - A Link to the Past (USA).png", zeldaMatch)

        val titleFallback = index.findBestMatchPath(
            fileName = "Rare Hack Game.zip",
            cleanTitle = "Rare Hack Game"
        )
        assertEquals("Named_Titles/Rare Hack Game (USA).png", titleFallback)
    }

    @Test
    fun romScanner_createPlatformFoldersCreatesMissingAndSkipsAliases() {
        val tempRoot = createTempDirectory("linuxthor_rom_folders_test").toFile()
        try {
            // Pre-create an alias folder ("3ds" for "n3ds") to ensure it is not duplicated
            File(tempRoot, "3ds").mkdirs()

            val platforms = listOfNotNull(
                PlatformRegistry.findById("n3ds"),
                PlatformRegistry.findById("gba"),
                PlatformRegistry.findById("snes")
            )
            val created = RomScanner.createPlatformFolders(tempRoot.absolutePath, platforms)
            assertEquals(2, created)
            assertTrue(!File(tempRoot, "n3ds").exists())
            assertTrue(File(tempRoot, "gba").isDirectory)
            assertTrue(File(tempRoot, "snes").isDirectory)

            // Re-running should be idempotent
            assertEquals(0, RomScanner.createPlatformFolders(tempRoot.absolutePath, platforms))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun platformRegistry_filtersLikelyEmulatorAppsAndSupportsBuiltInCustomCore() {
        assertTrue(PlatformRegistry.isLikelyEmulatorApp("org.dolphinemu.dolphinemu", "Dolphin"))
        assertTrue(PlatformRegistry.isLikelyEmulatorApp("it.dbtecno.pizzaboygba", "Pizza Boy GBA"))
        assertTrue(!PlatformRegistry.isLikelyEmulatorApp("com.android.chrome", "Chrome"))
        assertTrue(!PlatformRegistry.isLikelyEmulatorApp("com.linuxthor.app.dev", "LinuxThor Dev"))

        val customCore = com.linuxthor.app.data.CustomEmulatorConfig(
            platformId = "snes",
            id = "thor_custom_snes9x",
            displayName = "Thor Engine (Snes9x)",
            packageName = "com.linuxthor.app",
            retroArchCore = "libsnes9x_libretro_android.so",
            builtInLibretro = true
        ).toEmulatorOption()
        assertEquals(com.linuxthor.app.data.EmulatorLaunchMode.BUILT_IN_LIBRETRO, customCore.launchMode)
        assertTrue(customCore.packageNames.isEmpty())
    }

    @Test
    fun safPathResolution_preservesExactOnDiskFolderCasing() {
        val tempVolume = createTempDirectory("linuxthor_saf_case_test").toFile()
        try {
            val ps2Dir = File(tempVolume, "Roms/ps2").apply { mkdirs() }
            File(ps2Dir, "Grand Theft Auto III.chd").writeText("chd")

            // Exact-case root lookup preserves "Roms" even when queried as "ROMs"
            val matchedRoot = RomScanner.findDirectoryExactCase(tempVolume, "ROMs")
            assertNotNull(matchedRoot)
            assertEquals("Roms", matchedRoot!!.name)

            // Relative path resolver fixes mismatched casing for SAF tree URIs
            val resolved = com.linuxthor.app.launcher.EmulatorLauncher.resolveExactCaseRelativePath(
                tempVolume,
                "ROMs/PS2/grand theft auto iii.chd"
            )
            assertEquals("Roms/ps2/Grand Theft Auto III.chd", resolved)

            // DuckStation PS1 uses direct SAF boot mode
            val psx = PlatformRegistry.findById("psx")
            assertEquals(
                com.linuxthor.app.data.EmulatorLaunchMode.DUCKSTATION,
                psx?.emulators?.firstOrNull()?.launchMode
            )
        } finally {
            tempVolume.deleteRecursively()
        }
    }

    @Test
    fun thorUiState_withTransientPanelsClearedClosesOpenResultsButKeepsActiveDownloads() {
        val openState = com.linuxthor.app.state.ThorUiState(
            showCoreStatuses = true,
            lastRescanSummary = "Scanned 500 games",
            lastBackupSummary = "Saved backup",
            lastBiosCheckSummary = "1 missing",
            statusMessage = "Online check OK",
            deleteGameTarget = com.linuxthor.app.data.GameItem(
                id = "nes::/roms/nes/Test.nes",
                platformId = "nes",
                filePath = "/roms/nes/Test.nes",
                fileName = "Test.nes",
                cleanTitle = "Test",
                fileSizeBytes = 2048L
            ),
            emulatorAdvisor = com.linuxthor.app.state.EmulatorAdvisorState(statusText = "Online check OK"),
            appUpdate = com.linuxthor.app.state.AppUpdateState(
                currentVersion = "1.3.2",
                updateAvailable = true,
                statusText = "Update v1.3.3 available"
            )
        )
        val cleared = openState.withTransientPanelsCleared()
        assertEquals(false, cleared.showCoreStatuses)
        assertEquals(null, cleared.lastRescanSummary)
        assertEquals(null, cleared.lastBackupSummary)
        assertEquals(null, cleared.lastBiosCheckSummary)
        assertEquals(null, cleared.statusMessage)
        assertEquals(null, cleared.deleteGameTarget)
        assertEquals(null, cleared.emulatorAdvisor.statusText)
        assertEquals(false, cleared.appUpdate.updateAvailable)

        // Human-readable ROM size labels used in Delete Game confirmation and status messages
        assertEquals("0 B", com.linuxthor.app.state.ThorViewModel.formatFileSize(0L))
        assertEquals("512 B", com.linuxthor.app.state.ThorViewModel.formatFileSize(512L))
        assertEquals("4 KB", com.linuxthor.app.state.ThorViewModel.formatFileSize(4096L))
        assertEquals("12.5 MB", com.linuxthor.app.state.ThorViewModel.formatFileSize((12.5 * 1024 * 1024).toLong()))
        assertEquals("13.48 GB", com.linuxthor.app.state.ThorViewModel.formatFileSize(14_476_256_004L))

        // Active download stays visible when switching tabs
        val downloading = openState.copy(
            appUpdate = openState.appUpdate.copy(isDownloading = true, downloadProgress = 0.5f)
        )
        assertTrue(downloading.withTransientPanelsCleared().appUpdate.isDownloading)
    }

    @Test
    fun romScanner_discoversUnknownGameFoldersAndShowsExistingEmptyFolders() {
        val tempRoot = createTempDirectory("linuxthor_auto_folders_test").toFile()
        try {
            PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())

            val switchDir = File(tempRoot, "switch").apply { mkdirs() }
            File(switchDir, "Breath of the Wild.nsp").writeText("nsp")
            File(switchDir, "Mario Kart 8.nsz").writeText("nsz")

            val xboxDir = File(tempRoot, "xbox_classic").apply { mkdirs() }
            File(xboxDir, "Halo Combat Evolved.xiso").writeText("xiso")
            File(xboxDir, "readme.txt").writeText("ignored metadata")

            // Empty newly created unknown folder + ignored emulator/utility/hidden folders
            File(tempRoot, "ps_vita").mkdirs()
            File(tempRoot, "bios").apply { mkdirs() }.also { File(it, "scph1001.bin").writeText("bios") }
            File(tempRoot, "gpu_drivers").mkdirs()
            File(tempRoot, "nand").apply { mkdirs() }.also { File(it, "data/sysdata").mkdirs() }
            File(tempRoot, "sdmc").mkdirs()
            File(tempRoot, "mods").mkdirs()
            File(tempRoot, ".hidden_dir").apply { mkdirs() }.also { File(it, "secret.iso").writeText("x") }

            val discovered = RomScanner.discoverUnknownFolderPlatforms(listOf(tempRoot.absolutePath))
            val discoveredIds = discovered.map { it.id }.toSet()
            assertEquals(setOf("xbox_classic", "ps_vita"), discoveredIds)

            PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig(), discovered)
            val scanned = RomScanner.scan(listOf(tempRoot.absolutePath))

            assertEquals(2, scanned["switch"]?.size)
            assertEquals(1, scanned["xbox_classic"]?.size)
            assertEquals("Halo Combat Evolved", scanned["xbox_classic"]?.first()?.cleanTitle)
            assertTrue(scanned.containsKey("ps_vita"))
            assertEquals(0, scanned["ps_vita"]?.size)
            assertEquals(null, scanned["bios"])
            assertEquals(null, scanned["gpu_drivers"])
            assertEquals(null, scanned["nand"])

            // Visible platforms list non-empty folders first, followed by newly created empty folders
            val uiState = com.linuxthor.app.state.ThorUiState(gamesByPlatform = scanned)
            val visibleIds = uiState.visiblePlatforms.map { it.id }
            assertEquals(listOf("switch", "xbox_classic", "ps_vita"), visibleIds)
        } finally {
            PlatformRegistry.applyCustomConfig(com.linuxthor.app.data.CustomThorConfig())
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun romScanner_libraryFingerprintDetectsNewFoldersAndGames() {
        val tempRoot = createTempDirectory("linuxthor_fp_test").toFile()
        try {
            val n3dsDir = File(tempRoot, "n3ds").apply { mkdirs() }
            File(n3dsDir, "Ocarina of Time 3D.cci").writeText("3ds")

            val fp1 = RomScanner.computeLibraryFingerprint(listOf(tempRoot.absolutePath))
            val fp1Repeat = RomScanner.computeLibraryFingerprint(listOf(tempRoot.absolutePath))
            assertEquals(fp1, fp1Repeat)

            val switchDir = File(tempRoot, "switch").apply { mkdirs() }
            val fp2 = RomScanner.computeLibraryFingerprint(listOf(tempRoot.absolutePath))
            assertTrue(fp1 != fp2)

            File(switchDir, "Breath of the Wild.nsp").writeText("nsp-payload")
            val fp3 = RomScanner.computeLibraryFingerprint(listOf(tempRoot.absolutePath))
            assertTrue(fp2 != fp3)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun libretroCoreRepository_prefersNewerCorePackAndFallsBackToBundled() {
        val bundled = com.linuxthor.app.data.BundledCoreInfo(
            coreSo = "libmgba_libretro_android.so",
            displayName = "mGBA",
            platformLabel = "GBA",
            buildbotZip = "mgba_libretro_android.so.zip",
            bundledDate = "2026-12-18",
            bundledEpochMs = 1_797_580_800_000L
        )
        val newerPack = bundled.copy(
            bundledDate = "2026-12-22",
            bundledEpochMs = 1_797_926_400_000L
        )
        val olderPack = bundled.copy(
            bundledDate = "2026-12-10",
            bundledEpochMs = 1_796_889_600_000L
        )

        // Newer Core Pack wins over bundled fallback
        val (selectedNew, useNew) = com.linuxthor.app.data.LibretroCoreRepository.resolveActiveCoreInfo(
            bundled = bundled,
            corePack = newerPack,
            bundledExists = true,
            corePackExists = true
        )
        assertTrue(useNew)
        assertEquals("2026-12-22", selectedNew.bundledDate)

        // Older Core Pack falls back to newer bundled core
        val (selectedOld, useOld) = com.linuxthor.app.data.LibretroCoreRepository.resolveActiveCoreInfo(
            bundled = bundled,
            corePack = olderPack,
            bundledExists = true,
            corePackExists = true
        )
        assertEquals(false, useOld)
        assertEquals("2026-12-18", selectedOld.bundledDate)

        // Missing Core Pack falls back cleanly to bundled core
        val (selectedMissing, useMissing) = com.linuxthor.app.data.LibretroCoreRepository.resolveActiveCoreInfo(
            bundled = bundled,
            corePack = null,
            bundledExists = true,
            corePackExists = false
        )
        assertEquals(false, useMissing)
        assertEquals("2026-12-18", selectedMissing.bundledDate)

        // Date-based Core Pack version comparison works with AppUpdater
        assertTrue(com.linuxthor.app.launcher.AppUpdater.isNewerVersion("2026.12.22", "2026.12.18"))
        assertTrue(com.linuxthor.app.launcher.AppUpdater.isNewerVersion("2026.12.22.12", "2026.12.22"))
        assertEquals(false, com.linuxthor.app.launcher.AppUpdater.isNewerVersion("2026.12.22", "2026.12.22"))
    }

    @Test
    fun gameSortingAndPlayTimeFormatting_workAcrossAllModes() {
        val g1 = com.linuxthor.app.data.GameItem("snes::1", "snes", "/roms/snes/Zelda.sfc", "Zelda.sfc", "Zelda", 4_000_000L)
        val g2 = com.linuxthor.app.data.GameItem("snes::2", "snes", "/roms/snes/Chrono.sfc", "Chrono.sfc", "Chrono Trigger", 8_000_000L)
        val g3 = com.linuxthor.app.data.GameItem("snes::3", "snes", "/roms/snes/Mario.sfc", "Mario.sfc", "Super Mario World", 1_000_000L)
        val list = listOf(g1, g2, g3)
        val playTimes = mapOf(g1.id to 7200L, g3.id to 1200L)
        val recents = listOf(g3.id, g1.id)

        assertEquals(
            listOf("Chrono Trigger", "Super Mario World", "Zelda"),
            com.linuxthor.app.state.ThorViewModel.sortGames(list, com.linuxthor.app.data.GameSortMode.TITLE_ASC, playTimes, recents).map { it.cleanTitle }
        )
        assertEquals(
            listOf("Chrono Trigger", "Zelda", "Super Mario World"),
            com.linuxthor.app.state.ThorViewModel.sortGames(list, com.linuxthor.app.data.GameSortMode.SIZE_DESC, playTimes, recents).map { it.cleanTitle }
        )
        assertEquals(
            listOf("Zelda", "Super Mario World", "Chrono Trigger"),
            com.linuxthor.app.state.ThorViewModel.sortGames(list, com.linuxthor.app.data.GameSortMode.PLAY_TIME_DESC, playTimes, recents).map { it.cleanTitle }
        )
        assertEquals(
            listOf("Super Mario World", "Zelda", "Chrono Trigger"),
            com.linuxthor.app.state.ThorViewModel.sortGames(list, com.linuxthor.app.data.GameSortMode.RECENT, playTimes, recents).map { it.cleanTitle }
        )

        assertEquals("", com.linuxthor.app.state.ThorViewModel.formatPlayTime(0L))
        assertEquals("<1m", com.linuxthor.app.state.ThorViewModel.formatPlayTime(35L))
        assertEquals("45m", com.linuxthor.app.state.ThorViewModel.formatPlayTime(45 * 60L))
        assertEquals("2h", com.linuxthor.app.state.ThorViewModel.formatPlayTime(7200L))
        assertEquals("3h 20m", com.linuxthor.app.state.ThorViewModel.formatPlayTime(3 * 3600L + 20 * 60L))
    }

    @Test
    fun settingsStore_exportsSettingsAndThorSavesToSdBackupZip() {
        val tempRoot = createTempDirectory("linuxthor_sd_zip_test").toFile()
        try {
            val fakeStorage = File(tempRoot, "storage").apply { mkdirs() }
            val fakeSd = File(fakeStorage, "FF5F-EA65").apply { mkdirs() }
            val fakeRoms = File(tempRoot, "ROMs").apply { mkdirs() }
            val fakeSaves = File(tempRoot, "thor_saves").apply { mkdirs() }
            File(fakeSaves, "gba_zelda.srm").writeText("SRAM_DATA_123")
            File(fakeSaves, "gba_zelda.state").writeText("STATE_DATA_456")

            val (zipTarget, usedSd) = com.linuxthor.app.data.SettingsStore.resolveSdBackupZipFile(
                romRoots = listOf(fakeRoms.absolutePath),
                fallbackDir = tempRoot,
                storageRoot = fakeStorage
            )
            assertTrue(usedSd)
            assertTrue(zipTarget.absolutePath.startsWith(File(fakeSd, "LinuxThorBackup").absolutePath))

            val settings = com.linuxthor.app.data.UserSettings(
                playTimeSecondsByGameId = mapOf("gba::zelda" to 5400L)
            )
            val result = com.linuxthor.app.data.SettingsStore.exportSavesAndSettingsZip(
                settings = settings,
                thorSavesDir = fakeSaves,
                targetZipFile = zipTarget,
                usedSdCard = usedSd
            ).getOrThrow()

            assertEquals(2, result.saveFileCount)
            assertTrue(result.archiveFile.exists())

            val entries = java.util.zip.ZipFile(result.archiveFile).use { zf ->
                zf.entries().toList().map { it.name }.toSet()
            }
            assertTrue("linuxthor_backup.json" in entries)
            assertTrue("thor_saves/gba_zelda.srm" in entries)
            assertTrue("thor_saves/gba_zelda.state" in entries)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun wifiTransferServer_sanitizesPathsAndStreamsAuthenticatedUpload() {
        val tempRoot = createTempDirectory("linuxthor_wifi_test").toFile()
        try {
            val gbaDir = File(tempRoot, "gba").apply { mkdirs() }
            assertEquals(null, com.linuxthor.app.data.WifiTransferServer.sanitizeFolderName("../etc"))
            assertEquals(null, com.linuxthor.app.data.WifiTransferServer.sanitizeFolderName("a/b"))
            assertEquals("gba", com.linuxthor.app.data.WifiTransferServer.sanitizeFolderName("gba"))
            assertEquals("Mario.gba", com.linuxthor.app.data.WifiTransferServer.sanitizeFileName("../../Mario.gba"))
            assertEquals(null, com.linuxthor.app.data.WifiTransferServer.sanitizeFileName(".hidden"))
            assertEquals(null, com.linuxthor.app.data.WifiTransferServer.resolveSafeTargetDir(tempRoot, "../escape"))

            var uploadedPath: String? = null
            val server = com.linuxthor.app.data.WifiTransferServer(
                romRootDir = tempRoot,
                availableFoldersProvider = { listOf("gba", "snes") },
                onFileUploaded = { _, file -> uploadedPath = file.absolutePath }
            )
            val (_, pin) = server.start().getOrThrow()
            try {
                // Wrong PIN must be rejected with 403
                val badConn = java.net.URL("http://127.0.0.1:${server.port}/api/folders?pin=0000")
                    .openConnection() as java.net.HttpURLConnection
                assertEquals(403, badConn.responseCode)
                badConn.disconnect()

                // Valid PIN upload streams file cleanly into gba/
                val payload = "TEST_GBA_ROM_BYTES_12345".toByteArray()
                val upConn = java.net.URL(
                    "http://127.0.0.1:${server.port}/api/upload?folder=gba&filename=TestGame.gba&pin=$pin"
                ).openConnection() as java.net.HttpURLConnection
                upConn.requestMethod = "POST"
                upConn.doOutput = true
                upConn.setFixedLengthStreamingMode(payload.size)
                upConn.outputStream.use { it.write(payload) }
                assertEquals(200, upConn.responseCode)
                upConn.disconnect()

                val expected = File(gbaDir, "TestGame.gba")
                assertTrue(expected.exists())
                assertEquals("TEST_GBA_ROM_BYTES_12345", expected.readText())
                assertEquals(expected.absolutePath, uploadedPath)
            } finally {
                server.stop()
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun nowPlayingHotkeys_providesTailoredEmulatorHints() {
        assertTrue(com.linuxthor.app.ui.nowPlayingHotkeysFor("Thor Engine (mGBA)").any { "Save" in it.second })
        assertTrue(com.linuxthor.app.ui.nowPlayingHotkeysFor("RetroArch 64 (Snes9x)").any { "L3 + R3" in it.first })
        assertTrue(com.linuxthor.app.ui.nowPlayingHotkeysFor("Eden (Switch)").any { "Turnip" in it.second })
        assertTrue(com.linuxthor.app.ui.nowPlayingHotkeysFor("Custom Unknown Emu").isNotEmpty())
    }
}
