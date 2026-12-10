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
}
