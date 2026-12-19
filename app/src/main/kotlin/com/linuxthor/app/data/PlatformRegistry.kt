package com.linuxthor.app.data

/**
 * Registry of supported platforms pre-configured for the AYN Thor ROMs layout.
 */
object PlatformRegistry {

    private const val RETROARCH_DOWNLOAD_URL = "https://www.retroarch.com/?page=platforms"

    private fun thorBuiltIn(
        id: String,
        name: String,
        coreSo: String,
        isRecommended: Boolean = true,
        recommendationReason: String = "Built-in Thor Engine: zero setup, auto-saves & unified controls"
    ) = EmulatorOption(
        id = id,
        displayName = "Thor Engine ($name)",
        packageNames = emptyList(),
        retroArchCore = coreSo,
        launchMode = EmulatorLaunchMode.BUILT_IN_LIBRETRO,
        isRecommended = isRecommended,
        recommendationReason = recommendationReason,
        downloadUrl = "https://github.com/melane1978/LinuxThor/releases"
    )

    private fun retroArch64(
        id: String,
        name: String,
        core: String,
        isRecommended: Boolean = false,
        recommendationReason: String? = null
    ) = EmulatorOption(
        id = id,
        displayName = "RetroArch 64 ($name)",
        packageNames = listOf("com.retroarch.aarch64", "com.retroarch"),
        activityClass = "com.retroarch.browser.retroactivity.RetroActivityFuture",
        retroArchCore = core,
        launchMode = EmulatorLaunchMode.RETROARCH,
        isRecommended = isRecommended,
        recommendationReason = recommendationReason,
        downloadUrl = RETROARCH_DOWNLOAD_URL
    )

    private fun retroArchStd(
        id: String,
        name: String,
        core: String,
        isRecommended: Boolean = false,
        recommendationReason: String? = null
    ) = EmulatorOption(
        id = id,
        displayName = "RetroArch ($name)",
        packageNames = listOf("com.retroarch", "com.retroarch.aarch64"),
        activityClass = "com.retroarch.browser.retroactivity.RetroActivityFuture",
        retroArchCore = core,
        launchMode = EmulatorLaunchMode.RETROARCH,
        isRecommended = isRecommended,
        recommendationReason = recommendationReason,
        downloadUrl = RETROARCH_DOWNLOAD_URL
    )

    private val builtInPlatforms: List<PlatformSpec> = listOf(
        PlatformSpec(
            id = "n3ds",
            shortName = "3DS",
            fullName = "Nintendo 3DS",
            folderAliases = listOf("n3ds", "nd3ds", "3ds"),
            extensions = setOf("3ds", "cci", "cxi", "cia", "app", "3dsx"),
            accentColorHex = 0xFFEF4444,
            libretroSystemName = "Nintendo - Nintendo 3DS",
            isDualScreen = true,
            emuGenWikiSlug = "Nintendo_3DS_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "azahar",
                    displayName = "Azahar (Dual Screen)",
                    packageNames = listOf(
                        "org.azahar_emu.azahar",
                        "io.github.azahar_emu.azahar",
                        "io.github.lime3ds.android",
                        "org.citra.citra_emu",
                        "org.citra.emu"
                    ),
                    launchMode = EmulatorLaunchMode.AZAHAR,
                    isRecommended = true,
                    recommendationReason = "Best for Thor: native dual-screen 3DS layout & Vulkan",
                    downloadUrl = "https://github.com/azahar-emu/azahar/releases",
                    githubRepo = "azahar-emu/azahar"
                ),
                retroArch64("ra_citra", "Citra", "citra_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "nds",
            shortName = "NDS",
            fullName = "Nintendo DS",
            folderAliases = listOf("nds", "ds"),
            extensions = setOf("nds", "zip", "7z", "dsi"),
            accentColorHex = 0xFF38BDF8,
            libretroSystemName = "Nintendo - Nintendo DS",
            isDualScreen = true,
            emuGenWikiSlug = "Nintendo_DS_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "melonds",
                    displayName = "melonDS (Dual Screen)",
                    packageNames = listOf(
                        "me.magnum.melonds",
                        "me.magnum.melonds.nightly",
                        "me.magnum.melonds.dualscreen"
                    ),
                    launchMode = EmulatorLaunchMode.MELONDS,
                    isRecommended = true,
                    recommendationReason = "Best for Thor: native dual-screen DS, accurate & free",
                    downloadUrl = "https://github.com/rafaelvcaetano/melonDS-android/releases",
                    githubRepo = "rafaelvcaetano/melonDS-android"
                ),
                EmulatorOption(
                    id = "drastic",
                    displayName = "DraStic DS",
                    packageNames = listOf("com.dsemu.drastic"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    recommendationReason = "Discontinued on Play Store (supported if already installed)"
                ),
                retroArch64("ra_melonds", "melonDS DS", "melondsds_libretro_android.so"),
                retroArch64("ra_desmume", "DeSmuME", "desmume_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "gc",
            shortName = "GC",
            fullName = "Nintendo GameCube",
            folderAliases = listOf("gc", "gamecube", "ngc"),
            extensions = setOf("rvz", "iso", "gcm", "gcz", "ciso", "wia", "chd"),
            accentColorHex = 0xFF8B5CF6,
            libretroSystemName = "Nintendo - GameCube",
            emuGenWikiSlug = "GameCube_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "dolphin",
                    displayName = "Dolphin",
                    packageNames = listOf(
                        "org.dolphinemu.dolphinemu",
                        "org.dolphinemu.dolphinemu.debug",
                        "org.mm.jr"
                    ),
                    launchMode = EmulatorLaunchMode.DOLPHIN,
                    isRecommended = true,
                    recommendationReason = "Best accuracy & 3x+ Vulkan upscaling on Snapdragon 8 Gen 2",
                    downloadUrl = "https://dolphin-emu.org/download/"
                ),
                retroArch64("ra_dolphin", "Dolphin", "dolphin_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "ps2",
            shortName = "PS2",
            fullName = "PlayStation 2",
            folderAliases = listOf("ps2"),
            extensions = setOf("chd", "iso", "cso", "gz", "bin"),
            accentColorHex = 0xFF3B82F6,
            libretroSystemName = "Sony - PlayStation 2",
            requiresBiosHint = "PS2 BIOS required in NetherSX2",
            emuGenWikiSlug = "PlayStation_2_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "nethersx2",
                    displayName = "NetherSX2 / AetherSX2",
                    packageNames = listOf("xyz.aethersx2.android"),
                    launchMode = EmulatorLaunchMode.NETHERSX2,
                    isRecommended = true,
                    recommendationReason = "Best PS2 compatibility & smooth 2x-3x Vulkan on Thor",
                    downloadUrl = "https://github.com/Trixarian/NetherSX2-patch/releases",
                    githubRepo = "Trixarian/NetherSX2-patch"
                ),
                EmulatorOption(
                    id = "nethersx2_turnip",
                    displayName = "AetherSX2 Turnip",
                    packageNames = listOf("xyz.aethersx2.tturnip"),
                    launchMode = EmulatorLaunchMode.NETHERSX2,
                    downloadUrl = "https://github.com/Trixarian/NetherSX2-patch/releases",
                    githubRepo = "Trixarian/NetherSX2-patch"
                )
            )
        ),
        PlatformSpec(
            id = "psp",
            shortName = "PSP",
            fullName = "PlayStation Portable",
            folderAliases = listOf("psp"),
            extensions = setOf("iso", "cso", "chd", "pbp"),
            accentColorHex = 0xFF06B6D4,
            libretroSystemName = "Sony - PlayStation Portable",
            emuGenWikiSlug = "PlayStation_Portable_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "ppsspp",
                    displayName = "PPSSPP",
                    packageNames = listOf(
                        "org.ppsspp.ppsspp",
                        "org.ppsspp.ppssppgold"
                    ),
                    launchMode = EmulatorLaunchMode.PPSSPP,
                    isRecommended = true,
                    recommendationReason = "Gold standard for PSP: native Vulkan & crisp 4x upscaling",
                    downloadUrl = "https://www.ppsspp.org/download/",
                    githubRepo = "hrydgard/ppsspp"
                ),
                retroArch64("ra_ppsspp", "PPSSPP", "ppsspp_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "n64",
            shortName = "N64",
            fullName = "Nintendo 64",
            folderAliases = listOf("n64"),
            extensions = setOf("z64", "n64", "v64", "zip"),
            accentColorHex = 0xFF10B981,
            libretroSystemName = "Nintendo - Nintendo 64",
            emuGenWikiSlug = "Nintendo_64_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_mupen64",
                    "Mupen64Plus-Next",
                    "libmupen64plus_next_gles3_libretro_android.so"
                ),
                retroArch64(
                    "ra_mupen64",
                    "Mupen64Plus-Next",
                    "mupen64plus_next_gles3_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Best N64 core: high accuracy, upscaling & RetroAchievements"
                ),
                retroArchStd("ra_mupen64_std", "Mupen64Plus-Next", "mupen64plus_next_gles3_libretro_android.so"),
                EmulatorOption(
                    id = "m64plusfz",
                    displayName = "M64Plus FZ",
                    packageNames = listOf(
                        "org.mupen64plusae.v3.fzurita",
                        "org.mupen64plusae.v3.fzurita.pro"
                    ),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    downloadUrl = "https://play.google.com/store/apps/details?id=org.mupen64plusae.v3.fzurita"
                )
            )
        ),
        PlatformSpec(
            id = "snes",
            shortName = "SNES",
            fullName = "Super Nintendo",
            folderAliases = listOf("snes", "sfc"),
            extensions = setOf("sfc", "smc", "zip"),
            accentColorHex = 0xFFA855F7,
            libretroSystemName = "Nintendo - Super Nintendo Entertainment System",
            emuGenWikiSlug = "Super_Nintendo_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_snes9x",
                    "Snes9x",
                    "libsnes9x_libretro_android.so"
                ),
                retroArch64(
                    "ra_snes9x",
                    "Snes9x",
                    "snes9x_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Fast, rock-solid SNES compatibility with low input lag"
                ),
                retroArchStd("ra_snes9x_std", "Snes9x", "snes9x_libretro_android.so"),
                retroArch64("ra_bsnes", "bsnes", "bsnes_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "nes",
            shortName = "NES",
            fullName = "Nintendo Entertainment System",
            folderAliases = listOf("nes", "famicom"),
            extensions = setOf("nes", "zip", "unf", "fds"),
            accentColorHex = 0xFFF43F5E,
            libretroSystemName = "Nintendo - Nintendo Entertainment System",
            emuGenWikiSlug = "Nintendo_Entertainment_System_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_fceumm",
                    "FCEUmm",
                    "libfceumm_libretro_android.so"
                ),
                retroArch64(
                    "ra_fceumm",
                    "FCEUmm",
                    "fceumm_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Broadest NES mapper support & great ROM hack compatibility"
                ),
                retroArchStd("ra_fceumm_std", "FCEUmm", "fceumm_libretro_android.so"),
                retroArch64("ra_nestopia", "Nestopia UE", "nestopia_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "gba",
            shortName = "GBA",
            fullName = "Game Boy Advance",
            folderAliases = listOf("gba"),
            extensions = setOf("gba", "zip"),
            accentColorHex = 0xFF6366F1,
            libretroSystemName = "Nintendo - Game Boy Advance",
            emuGenWikiSlug = "Game_Boy_Advance_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_mgba",
                    "mGBA",
                    "libmgba_libretro_android.so"
                ),
                retroArch64(
                    "ra_mgba",
                    "mGBA",
                    "mgba_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Most accurate GBA core with fast-forward & shader support"
                ),
                retroArchStd("ra_mgba_std", "mGBA", "mgba_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "gbc",
            shortName = "GBC",
            fullName = "Game Boy Color",
            folderAliases = listOf("gbc", "gb"),
            extensions = setOf("gbc", "gb", "zip"),
            accentColorHex = 0xFFEAB308,
            libretroSystemName = "Nintendo - Game Boy Color",
            emuGenWikiSlug = "Game_Boy/Game_Boy_Color_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_gambatte",
                    "Gambatte",
                    "libgambatte_libretro_android.so"
                ),
                retroArch64(
                    "ra_gambatte",
                    "Gambatte",
                    "gambatte_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Cycle-accurate GB/GBC core with custom color palettes"
                ),
                retroArchStd("ra_gambatte_std", "Gambatte", "gambatte_libretro_android.so"),
                retroArch64("ra_sameboy", "SameBoy", "sameboy_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "megadrive",
            shortName = "MD",
            fullName = "Sega Mega Drive",
            folderAliases = listOf("megadrive", "genesis", "md"),
            extensions = setOf("md", "gen", "bin", "smd", "zip"),
            accentColorHex = 0xFF2563EB,
            libretroSystemName = "Sega - Mega Drive - Genesis",
            emuGenWikiSlug = "Sega_Genesis_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_genesisplus",
                    "Genesis Plus GX",
                    "libgenesis_plus_gx_libretro_android.so"
                ),
                retroArch64(
                    "ra_genesisplus",
                    "Genesis Plus GX",
                    "genesis_plus_gx_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Top accuracy for Genesis/Mega Drive & ROM hacks"
                ),
                retroArchStd("ra_genesisplus_std", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "mame",
            shortName = "MAME",
            fullName = "Arcade (MAME)",
            folderAliases = listOf("mame", "arcade", "fbneo"),
            extensions = setOf("zip"),
            accentColorHex = 0xFFF97316,
            libretroSystemName = "MAME",
            emuGenWikiSlug = "Arcade_emulators",
            emulators = listOf(
                thorBuiltIn(
                    "thor_fbneo",
                    "FinalBurn Neo",
                    "libfbneo_libretro_android.so"
                ),
                thorBuiltIn(
                    "thor_mame2003",
                    "MAME 2003-Plus",
                    "libmame2003_plus_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Built-in MAME 2003-Plus core for older MAME 0.78 ROM sets"
                ),
                retroArch64(
                    "ra_mame",
                    "MAME Current",
                    "mamearcade_libretro_android.so",
                    isRecommended = false,
                    recommendationReason = "Best modern MAME core on 64-bit ARM"
                ),
                retroArch64("ra_mame2003", "MAME 2003-Plus", "mame2003_plus_libretro_android.so"),
                retroArch64("ra_fbneo", "FinalBurn Neo", "fbneo_libretro_android.so")
            )
        ),
        // Extra platforms ready if copied over later from the Seagate drive
        PlatformSpec(
            id = "psx",
            shortName = "PS1",
            fullName = "PlayStation 1",
            folderAliases = listOf("psx", "ps1"),
            extensions = setOf("chd", "cue", "pbp", "iso", "m3u"),
            accentColorHex = 0xFF94A3B8,
            libretroSystemName = "Sony - PlayStation",
            requiresBiosHint = "PS1 BIOS recommended",
            emuGenWikiSlug = "PlayStation_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "duckstation",
                    displayName = "DuckStation",
                    packageNames = listOf("com.github.stenzek.duckstation"),
                    launchMode = EmulatorLaunchMode.DUCKSTATION,
                    isRecommended = true,
                    recommendationReason = "Best PS1 emulator: PGXP geometry fix & crisp Vulkan upscaling",
                    downloadUrl = "https://github.com/stenzek/duckstation/releases",
                    githubRepo = "stenzek/duckstation"
                ),
                retroArch64("ra_swanstation", "SwanStation", "swanstation_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "wiiu",
            shortName = "Wii U",
            fullName = "Nintendo Wii U",
            folderAliases = listOf("wiiu"),
            extensions = setOf("wua", "wux", "wud", "rpx"),
            accentColorHex = 0xFF0EA5E9,
            libretroSystemName = "Nintendo - Wii U",
            isDualScreen = true,
            emuGenWikiSlug = "Wii_U_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "cemu",
                    displayName = "Cemu (Dual Screen)",
                    packageNames = listOf("info.cemu.cemu", "info.cemu.cemu.debug"),
                    launchMode = EmulatorLaunchMode.CEMU,
                    isRecommended = true,
                    recommendationReason = "Best for Thor: standalone Android Wii U with dual-screen GamePad",
                    downloadUrl = "https://github.com/SSimco/Cemu/releases",
                    githubRepo = "SSimco/Cemu"
                )
            )
        ),
        PlatformSpec(
            id = "3do",
            shortName = "3DO",
            fullName = "3DO Interactive",
            folderAliases = listOf("3do"),
            extensions = setOf("chd", "iso", "cue"),
            accentColorHex = 0xFFEC4899,
            libretroSystemName = "The 3DO Company - 3DO",
            requiresBiosHint = "3DO BIOS required in RetroArch",
            emuGenWikiSlug = "3DO_emulators",
            emulators = listOf(
                retroArch64(
                    "ra_opera",
                    "Opera",
                    "opera_libretro_android.so",
                    isRecommended = true,
                    recommendationReason = "Best active 3DO core in RetroArch 64"
                )
            )
        ),
        PlatformSpec(
            id = "dos",
            shortName = "DOS",
            fullName = "MS-DOS",
            folderAliases = listOf("dos", "msdos"),
            extensions = setOf("zip", "dosz", "exe", "com", "bat"),
            accentColorHex = 0xFF22C55E,
            libretroSystemName = "DOS",
            emuGenWikiSlug = "DOS_emulators",
            emulators = listOf(
                retroArch64(
                    "ra_dosbox",
                    "DOSBox Pure",
                    "dosbox_pure_libretro_android.so",
                    isRecommended = true,
                    recommendationReason = "Plays zipped DOS games directly with automatic gamepad mapping"
                )
            )
        ),
        PlatformSpec(
            id = "saturn",
            shortName = "SAT",
            fullName = "Sega Saturn",
            folderAliases = listOf("saturn"),
            extensions = setOf("chd", "cue", "iso"),
            accentColorHex = 0xFF60A5FA,
            libretroSystemName = "Sega - Saturn",
            emuGenWikiSlug = "Sega_Saturn_emulators",
            emulators = listOf(
                retroArch64(
                    "ra_yabasanshiro",
                    "YabaSanshiro",
                    "yabasanshiro_libretro_android.so",
                    isRecommended = true,
                    recommendationReason = "Fastest Saturn core on Android with high-res rendering"
                ),
                retroArch64("ra_beetle_saturn", "Beetle Saturn", "mednafen_saturn_libretro_android.so")
            )
        ),
        PlatformSpec(
            id = "segacd",
            shortName = "SCD",
            fullName = "Sega Mega-CD",
            folderAliases = listOf("segacd", "megacd"),
            extensions = setOf("chd", "cue", "iso"),
            accentColorHex = 0xFF38BDF8,
            libretroSystemName = "Sega - Mega-CD - Sega CD",
            emuGenWikiSlug = "Sega_CD_emulators",
            emulators = listOf(
                retroArch64(
                    "ra_segacd",
                    "Genesis Plus GX",
                    "genesis_plus_gx_libretro_android.so",
                    isRecommended = true,
                    recommendationReason = "Most accurate Sega CD / Mega-CD core"
                )
            )
        ),
        PlatformSpec(
            id = "pcenginecd",
            shortName = "PCE",
            fullName = "PC Engine CD",
            folderAliases = listOf("pcenginecd", "pcengine"),
            extensions = setOf("chd", "cue", "pce", "zip"),
            accentColorHex = 0xFFF59E0B,
            libretroSystemName = "NEC - PC Engine CD - TurboGrafx-CD",
            emuGenWikiSlug = "PC_Engine_(TurboGrafx-16)_emulators",
            emulators = listOf(
                retroArch64(
                    "ra_pce",
                    "Beetle PCE",
                    "mednafen_pce_libretro_android.so",
                    isRecommended = true,
                    recommendationReason = "Cycle-accurate PC Engine / TurboGrafx-CD core"
                )
            )
        ),
        PlatformSpec(
            id = "ps3",
            shortName = "PS3",
            fullName = "PlayStation 3",
            folderAliases = listOf("ps3"),
            extensions = setOf("iso", "pkg", "bin", "chd"),
            accentColorHex = 0xFF6366F1,
            libretroSystemName = "Sony - PlayStation 3",
            requiresBiosHint = "PS3 firmware required in RPCSX/aPS3e",
            emuGenWikiSlug = "PlayStation_3_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "rpcsx",
                    displayName = "RPCSX (PS3)",
                    packageNames = listOf("net.rpcsx", "net.rpcsx.debug"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    isRecommended = true,
                    recommendationReason = "Active Android PS3 port with Vulkan & Turnip driver support",
                    downloadUrl = "https://github.com/RPCSX/rpcsx-ui-android/releases",
                    githubRepo = "RPCSX/rpcsx-ui-android"
                ),
                EmulatorOption(
                    id = "aps3e",
                    displayName = "aPS3e (PS3)",
                    packageNames = listOf("aenu.aps3e", "aenu.aps3e.pro"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    downloadUrl = "https://github.com/aenu1/aps3e/releases",
                    githubRepo = "aenu1/aps3e"
                )
            )
        ),
        PlatformSpec(
            id = "switch",
            shortName = "NSW",
            fullName = "Nintendo Switch",
            folderAliases = listOf("switch", "nsw"),
            extensions = setOf("nsp", "xci", "nsz", "xcz", "nca", "nro"),
            accentColorHex = 0xFFEF4444,
            libretroSystemName = "Nintendo - Nintendo Switch",
            emuGenWikiSlug = "Nintendo_Switch_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "eden",
                    displayName = "Eden / Citron / Sudachi",
                    packageNames = listOf(
                        "dev.eden.eden_emulator",
                        "org.citron.citron_emu",
                        "org.sudachi.sudachi_emu",
                        "org.yuzu.yuzu_emu"
                    ),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    isRecommended = true,
                    recommendationReason = "Best Switch performance on Snapdragon 8 Gen 2 + Turnip drivers",
                    downloadUrl = "https://github.com/eden-emulator/Releases/releases",
                    githubRepo = "eden-emulator/Releases"
                ),
                EmulatorOption(
                    id = "peanuts_native",
                    displayName = "Peanuts Native",
                    packageNames = listOf("dev.nxnative.android.peanuts"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    recommendationReason = "Static ARM64 recompiler for supported Switch titles + Eden Duo support",
                    downloadUrl = "https://github.com/igawa6/peanuts-native/releases",
                    githubRepo = "igawa6/peanuts-native"
                )
            )
        ),
        PlatformSpec(
            id = "wii",
            shortName = "Wii",
            fullName = "Nintendo Wii",
            folderAliases = listOf("wii"),
            extensions = setOf("rvz", "wbfs", "iso", "ciso", "gcz", "wia"),
            accentColorHex = 0xFF38BDF8,
            libretroSystemName = "Nintendo - Wii",
            emuGenWikiSlug = "Wii_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "dolphin_wii",
                    displayName = "Dolphin",
                    packageNames = listOf(
                        "org.dolphinemu.dolphinemu",
                        "org.dolphinemu.dolphinemu.debug",
                        "org.mm.jr"
                    ),
                    launchMode = EmulatorLaunchMode.DOLPHIN,
                    isRecommended = true,
                    recommendationReason = "Best Wii emulator with Vulkan & custom controller profiles",
                    downloadUrl = "https://dolphin-emu.org/download/"
                )
            )
        ),
        PlatformSpec(
            id = "dreamcast",
            shortName = "DC",
            fullName = "Sega Dreamcast",
            folderAliases = listOf("dreamcast", "dc"),
            extensions = setOf("chd", "cdi", "gdi", "cue"),
            accentColorHex = 0xFFF97316,
            libretroSystemName = "Sega - Dreamcast",
            emuGenWikiSlug = "Sega_Dreamcast_emulators",
            emulators = listOf(
                EmulatorOption(
                    id = "flycast",
                    displayName = "Flycast",
                    packageNames = listOf("com.flycast.emulator"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    isRecommended = true,
                    recommendationReason = "Best Dreamcast accuracy, NAOMI/Atomiswave & Vulkan support",
                    downloadUrl = "https://github.com/flyinghead/flycast/releases",
                    githubRepo = "flyinghead/flycast"
                ),
                EmulatorOption(
                    id = "redream",
                    displayName = "Redream",
                    packageNames = listOf("io.recompiled.redream"),
                    launchMode = EmulatorLaunchMode.GENERIC_VIEW,
                    downloadUrl = "https://redream.io/download"
                ),
                retroArch64("ra_flycast", "Flycast", "flycast_libretro_android.so")
            )
        )
    )

    @Volatile
    private var mergedPlatforms: List<PlatformSpec> = builtInPlatforms

    @Volatile
    private var byId: Map<String, PlatformSpec> = builtInPlatforms.associateBy { it.id }

    @Volatile
    private var cachedDiscoveredPlatforms: List<PlatformSpec> = emptyList()

    val platforms: List<PlatformSpec>
        get() = mergedPlatforms

    val discoveredPlatforms: List<PlatformSpec>
        get() = cachedDiscoveredPlatforms

    /**
     * Merges user-defined emulators, custom platforms from linuxthor_custom.json, and
     * auto-discovered ROM folders on top of the built-in registry so new systems work automatically.
     */
    fun applyCustomConfig(
        config: CustomThorConfig,
        discoveredPlatforms: List<PlatformSpec> = emptyList()
    ) {
        val customByPlatform = config.customEmulators.groupBy { it.platformId.trim().lowercase() }

        val updatedBuiltIns = builtInPlatforms.map { spec ->
            val extras = customByPlatform[spec.id].orEmpty().map { it.toEmulatorOption() }
            if (extras.isEmpty()) {
                spec
            } else {
                val extraIds = extras.map { it.id }.toSet()
                val keptBuiltIns = spec.emulators.filterNot { it.id in extraIds }
                spec.copy(emulators = extras + keptBuiltIns)
            }
        }

        val existingIds = updatedBuiltIns.map { it.id }.toMutableSet()
        val existingAliases = updatedBuiltIns
            .flatMap { it.folderAliases }
            .map { it.lowercase() }
            .toMutableSet()

        val extraPlatforms = config.customPlatforms.mapNotNull { cp ->
            val spec = cp.toPlatformSpec()
            if (spec.id.isBlank() || spec.id in existingIds) return@mapNotNull null
            existingIds += spec.id
            spec.folderAliases.forEach { existingAliases += it.lowercase() }
            val extraEmus = customByPlatform[spec.id].orEmpty().map { it.toEmulatorOption() }
            if (extraEmus.isEmpty()) spec else spec.copy(emulators = extraEmus + spec.emulators)
        }

        val autoPlatforms = discoveredPlatforms.mapNotNull { spec ->
            if (spec.id.isBlank() || spec.id in existingIds) return@mapNotNull null
            if (spec.folderAliases.any { it.lowercase() in existingAliases }) return@mapNotNull null
            existingIds += spec.id
            spec.folderAliases.forEach { existingAliases += it.lowercase() }
            val extraEmus = customByPlatform[spec.id].orEmpty().map { it.toEmulatorOption() }
            if (extraEmus.isEmpty()) spec else spec.copy(emulators = extraEmus + spec.emulators)
        }

        val combined = updatedBuiltIns + extraPlatforms + autoPlatforms
        cachedDiscoveredPlatforms = autoPlatforms
        mergedPlatforms = combined
        byId = combined.associateBy { it.id }
    }

    fun findById(id: String): PlatformSpec? = byId[id]

    fun findByFolderName(folderName: String): PlatformSpec? {
        val normalized = folderName.trim().lowercase()
        return mergedPlatforms.firstOrNull { spec ->
            spec.folderAliases.any { it.equals(normalized, ignoreCase = true) }
        }
    }

    private val emulatorKeywords = listOf(
        "emu", "retroarch", "libretro", "dolphin", "azahar", "citra", "lime3ds",
        "melonds", "drastic", "ppsspp", "duckstation", "aethersx", "nethersx",
        "cemu", "flycast", "redream", "mupen", "m64plus", "pizzaboy", "pizza boy",
        "lemuroid", "myboy", "my boy", "myoldboy", "snes9x", "epsxe", "fpse",
        "rpcs", "aps3e", "yuzu", "sudachi", "citron", "eden", "peanuts", "vita3k", "dosbox",
        "scummvm", "mame", "fbneo", "winlator", "gamehub", "yabasanshiro", "skyemu", "desmume"
    )

    /**
     * Heuristic filter to surface emulator apps first in the Bind picker (excluding LinuxThor itself).
     */
    fun isLikelyEmulatorApp(packageName: String, label: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isBlank() || pkg.startsWith("com.linuxthor.")) return false

        val knownPackages = mergedPlatforms.asSequence()
            .flatMap { it.emulators.asSequence() }
            .flatMap { it.packageNames.asSequence() }
            .any { it.equals(pkg, ignoreCase = true) }
        if (knownPackages) return true

        val lbl = label.trim().lowercase()
        return emulatorKeywords.any { kw -> pkg.contains(kw) || lbl.contains(kw) }
    }
}
