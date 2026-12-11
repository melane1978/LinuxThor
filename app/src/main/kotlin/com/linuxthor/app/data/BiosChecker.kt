package com.linuxthor.app.data

import android.os.Environment
import java.io.File

enum class BiosCheckState {
    FOUND,
    MISSING,
    EMULATOR_MANAGED
}

data class MissingBiosPrompt(
    val game: GameItem,
    val title: String,
    val requiredFiles: List<String>,
    val expectedLocations: List<String>,
    val explanation: String
)

data class PlatformBiosStatus(
    val platformId: String,
    val platformShortName: String,
    val state: BiosCheckState,
    val requiredFiles: String,
    val detail: String
)

/**
 * Checks required BIOS, firmware, and key files across shared storage (/RetroArch/system and ROM folders)
 * and provides platform-specific guidance for emulators that keep BIOS/keys in private app storage.
 */
object BiosChecker {

    /**
     * Common SNK Neo Geo MVS/AES archive prefixes/names found in MAME and FinalBurn Neo sets.
     * These arcade titles require neogeo.zip to boot.
     */
    private val neoGeoExactNames = setOf(
        "2020bb", "3countb", "alpham2", "androdun", "aodk", "aof", "aof2", "aof3",
        "b2b", "bakatono", "bangbead", "bjourney", "blazstar", "breakers", "breakrev",
        "bstars", "bstars2", "burningf", "crswd2bl", "crsword", "ct2k3sa", "ct2k3sp",
        "cthd2003", "ctomaday", "cyberlip", "diggerma", "doubledr", "eightman",
        "fatfursp", "fatfury1", "fatfury2", "fatfury3", "fbfrenzy", "fightfev",
        "flipshot", "galaxyfg", "ganryu", "garou", "ghostlop", "goalx3", "gowcaizr",
        "gpilots", "gururin", "ironclad", "irrmaze", "janshin", "jockeygp", "joyjoy",
        "kabukikl", "karnovr", "kizuna", "kof94", "kof95", "kof96", "kof97", "kof98",
        "kof99", "kof2000", "kof2001", "kof2002", "kof2003", "kotm", "kotm2",
        "lans2004", "lastblad", "lastbld2", "lbowling", "legendos", "lresort",
        "magdrop2", "magdrop3", "maglord", "mahretsu", "marukodq", "matrim",
        "miexchng", "minasan", "mosyougi", "mslug", "mslug2", "mslug3", "mslug4",
        "mslug5", "mslugx", "mutnat", "nam1975", "ncombat", "ncommand", "neobombe",
        "neocup98", "neodrift", "neomrdo", "ninjamas", "nitd", "overtop", "panicbom",
        "pbobbl2n", "pbobblen", "pgoal", "pnyaa", "popbounc", "preisle2", "pspikes2",
        "pulstar", "puzzledp", "puzzldpr", "quizdai2", "quizdais", "quizkof",
        "ragnagrd", "rbff1", "rbff2", "rbffspec", "ridhero", "roboarmy", "rotd",
        "s1945p", "samsho", "samsho2", "samsho3", "samsho4", "samsho5", "samsh5sp",
        "savagere", "sdodgeb", "sengoku", "sengoku2", "sengoku3", "shocktr2",
        "shocktro", "socbrawl", "sonicwi2", "sonicwi3", "spinmast", "ssideki",
        "ssideki2", "ssideki3", "ssideki4", "stakwin", "stakwin2", "strhoop",
        "superspy", "svc", "tophuntr", "tpgolf", "trally", "turfmast", "twinspri",
        "tws96", "viewpoin", "vliner", "wakuwak7", "wh1", "wh2", "wh2j", "whp",
        "wjammers", "zedblade", "zintrckb", "zupapa"
    )

    private val neoGeoPrefixes = listOf(
        "mslug", "kof9", "kof200", "samsho", "samsh5", "fatfur", "sonicwi",
        "lastbl", "rbff", "sengoku", "shocktr", "ssideki", "aof", "garou",
        "magdrop", "pbobbl", "breakers", "burningf", "bangbead", "wjammers"
    )

    fun isLikelyNeoGeoRom(fileName: String): Boolean {
        val base = fileName.substringBeforeLast('.').lowercase().trim()
        if (base.isEmpty() || base == "neogeo") return false
        if (base in neoGeoExactNames) return true
        return neoGeoPrefixes.any { prefix ->
            base.startsWith(prefix) && base.length <= prefix.length + 3
        }
    }

    fun defaultRetroArchSystemDir(): File {
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("/storage/emulated/0")
        val primary = File("$extRoot/RetroArch/system")
        return if (primary.exists()) primary else File("/storage/emulated/0/RetroArch/system")
    }

    /**
     * Fast pre-launch check for verifiable BIOS / key requirements on shared storage.
     * Returns null when everything required is present (or managed privately by a standalone emulator).
     */
    fun checkBeforeLaunch(
        game: GameItem,
        emulator: EmulatorOption,
        retroArchSystemDir: File = defaultRetroArchSystemDir()
    ): MissingBiosPrompt? {
        val platformId = game.platformId.lowercase()
        val romDir = File(game.filePath).parentFile
        val ext = File(game.filePath).extension.lowercase()

        // 1. Neo Geo arcade titles in MAME / FinalBurn Neo require neogeo.zip
        if (platformId == "mame" && isLikelyNeoGeoRom(game.fileName)) {
            val searchDirs = listOfNotNull(
                romDir,
                File(retroArchSystemDir, "fbneo"),
                retroArchSystemDir
            )
            if (!hasAnyFileIgnoreCase(searchDirs, setOf("neogeo.zip"))) {
                return MissingBiosPrompt(
                    game = game,
                    title = "Missing Neo Geo BIOS",
                    requiredFiles = listOf("neogeo.zip"),
                    expectedLocations = listOf(
                        romDir?.absolutePath ?: "/storage/emulated/0/Roms/mame",
                        "${retroArchSystemDir.absolutePath}/fbneo"
                    ),
                    explanation = "\"${game.cleanTitle}\" is a Neo Geo arcade title and needs neogeo.zip to boot in FinalBurn Neo or MAME."
                )
            }
        }

        // 2. RetroArch-hosted platforms with mandatory BIOS files in /RetroArch/system/
        if (emulator.launchMode == EmulatorLaunchMode.RETROARCH) {
            when (platformId) {
                "psx" -> {
                    val psxBios = setOf(
                        "scph5500.bin", "scph5501.bin", "scph5502.bin",
                        "scph1001.bin", "scph7001.bin", "psxonpsp660.bin"
                    )
                    if (!hasAnyFileIgnoreCase(listOf(retroArchSystemDir), psxBios)) {
                        return MissingBiosPrompt(
                            game = game,
                            title = "Missing PlayStation 1 BIOS",
                            requiredFiles = listOf("scph5501.bin (USA)", "scph5502.bin (EUR)", "scph5500.bin (JPN)"),
                            expectedLocations = listOf(retroArchSystemDir.absolutePath),
                            explanation = "RetroArch (SwanStation) requires a PS1 BIOS file to boot \"${game.cleanTitle}\"."
                        )
                    }
                }
                "segacd" -> {
                    val scdBios = setOf("bios_cd_u.bin", "bios_cd_e.bin", "bios_cd_j.bin")
                    if (!hasAnyFileIgnoreCase(listOf(retroArchSystemDir), scdBios)) {
                        return MissingBiosPrompt(
                            game = game,
                            title = "Missing Sega CD BIOS",
                            requiredFiles = listOf("bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"),
                            expectedLocations = listOf(retroArchSystemDir.absolutePath),
                            explanation = "Sega CD games require a region-matching BIOS file in RetroArch/system."
                        )
                    }
                }
                "saturn" -> {
                    val saturnBios = setOf("sega_101.bin", "mpr-17933.bin", "saturn_bios.bin")
                    val dirs = listOf(retroArchSystemDir, File(retroArchSystemDir, "yabasanshiro"))
                    if (!hasAnyFileIgnoreCase(dirs, saturnBios)) {
                        return MissingBiosPrompt(
                            game = game,
                            title = "Missing Sega Saturn BIOS",
                            requiredFiles = listOf("sega_101.bin", "mpr-17933.bin"),
                            expectedLocations = listOf(retroArchSystemDir.absolutePath),
                            explanation = "Sega Saturn emulation requires Saturn BIOS files for reliable booting."
                        )
                    }
                }
                "3do" -> {
                    val bios3do = setOf("panafz10.bin", "panafz1.bin", "panafz10-norsa.bin", "goldstar.bin")
                    if (!hasAnyFileIgnoreCase(listOf(retroArchSystemDir), bios3do)) {
                        return MissingBiosPrompt(
                            game = game,
                            title = "Missing 3DO BIOS",
                            requiredFiles = listOf("panafz10.bin (or panafz1.bin)"),
                            expectedLocations = listOf(retroArchSystemDir.absolutePath),
                            explanation = "3DO (Opera) requires a Panasonic FZ-10/FZ-1 BIOS file in RetroArch/system."
                        )
                    }
                }
                "pcenginecd" -> {
                    val pceBios = setOf("syscard3.pce", "syscard2.pce", "syscard1.pce")
                    if (!hasAnyFileIgnoreCase(listOf(retroArchSystemDir), pceBios)) {
                        return MissingBiosPrompt(
                            game = game,
                            title = "Missing PC Engine CD BIOS",
                            requiredFiles = listOf("syscard3.pce"),
                            expectedLocations = listOf(retroArchSystemDir.absolutePath),
                            explanation = "PC Engine CD / TurboGrafx-CD requires syscard3.pce in RetroArch/system."
                        )
                    }
                }
            }
        }

        // 3. Wii U encrypted formats (.wud/.wux) require keys.txt (unlike .wua)
        if (platformId == "wiiu" && ext in setOf("wud", "wux")) {
            val cemuDirs = listOfNotNull(
                romDir,
                File(retroArchSystemDir.parentFile?.parentFile ?: File("/storage/emulated/0"), "Cemu"),
                File("/storage/emulated/0/Cemu")
            )
            if (!hasAnyFileIgnoreCase(cemuDirs, setOf("keys.txt"))) {
                return MissingBiosPrompt(
                    game = game,
                    title = "Wii U Keys May Be Required",
                    requiredFiles = listOf("keys.txt (or convert ROM to .wua)"),
                    expectedLocations = listOf("Cemu settings / keys.txt"),
                    explanation = "Encrypted .${ext} Wii U images require keys.txt in Cemu. Using .wua format avoids needing keys."
                )
            }
        }

        return null
    }

    /**
     * Concise platform-specific BIOS / Keys / Firmware hint shown inside the troubleshooting
     * dialog whenever a game fails to boot or exits rapidly.
     */
    fun biosHintForPlatform(platformId: String, game: GameItem? = null): String? {
        return when (platformId.lowercase()) {
            "mame" -> {
                if (game != null && isLikelyNeoGeoRom(game.fileName)) {
                    "BIOS tip: \"${game.cleanTitle}\" is a Neo Geo game — place neogeo.zip in /Roms/mame/ or /RetroArch/system/fbneo/."
                } else {
                    "Tip: Arcade ROMs must match the core's ROM set. Neo Geo titles also require neogeo.zip in /Roms/mame/."
                }
            }
            "ps2" -> "BIOS tip: PS2 requires a PS2 BIOS (scph*.bin) imported inside NetherSX2 settings."
            "switch" -> "Keys tip: Switch emulators require prod.keys and official Switch Firmware installed inside the emulator."
            "n3ds" -> "Keys tip: .3ds ROMs must be decrypted (or import aes_keys.txt inside Azahar)."
            "wiiu" -> "Keys tip: .wud/.wux files require keys.txt in Cemu (.wua images work without keys)."
            "ps3" -> "Firmware tip: PS3 requires official PS3UPDAT.PUP firmware installed inside the emulator."
            "psx" -> "BIOS tip: PS1 requires scph5501.bin / scph5500.bin / scph5502.bin (in DuckStation or /RetroArch/system/)."
            "nds" -> "BIOS tip: RetroArch melonDS DS may require bios7.bin, bios9.bin & firmware.bin in /RetroArch/system/ (standalone melonDS includes FreeBIOS)."
            "segacd" -> "BIOS tip: Sega CD requires bios_CD_U.bin / bios_CD_E.bin / bios_CD_J.bin in /RetroArch/system/."
            "saturn" -> "BIOS tip: Saturn requires sega_101.bin / mpr-17933.bin in /RetroArch/system/."
            "dreamcast" -> "BIOS tip: Some Dreamcast games require dc_boot.bin in /RetroArch/system/dc/."
            "3do" -> "BIOS tip: 3DO requires panafz10.bin in /RetroArch/system/."
            "pcenginecd" -> "BIOS tip: PC Engine CD requires syscard3.pce in /RetroArch/system/."
            else -> null
        }
    }

    /**
     * Audits BIOS / Keys / Firmware readiness for every active platform that has ROMs on device.
     */
    fun scanBiosStatusForPlatforms(
        activePlatforms: List<PlatformSpec>,
        gamesByPlatform: Map<String, List<GameItem>>,
        retroArchSystemDir: File = defaultRetroArchSystemDir()
    ): List<PlatformBiosStatus> {
        val results = mutableListOf<PlatformBiosStatus>()

        for (platform in activePlatforms) {
            val games = gamesByPlatform[platform.id].orEmpty()
            val romDir = games.firstOrNull()?.let { File(it.filePath).parentFile }

            when (platform.id.lowercase()) {
                "mame" -> {
                    val neoGeoCount = games.count { isLikelyNeoGeoRom(it.fileName) }
                    if (neoGeoCount > 0) {
                        val dirs = listOfNotNull(romDir, File(retroArchSystemDir, "fbneo"), retroArchSystemDir)
                        val found = findFirstFileIgnoreCase(dirs, setOf("neogeo.zip"))
                        results += PlatformBiosStatus(
                            platformId = platform.id,
                            platformShortName = "MAME (Neo Geo)",
                            state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                            requiredFiles = "neogeo.zip",
                            detail = if (found != null) {
                                "Found in ${found.parentFile?.name ?: "storage"} ($neoGeoCount Neo Geo games ready)"
                            } else {
                                "Missing — $neoGeoCount Neo Geo games need neogeo.zip in /Roms/mame/ or /RetroArch/system/fbneo/"
                            }
                        )
                    }
                }
                "psx" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(retroArchSystemDir),
                        setOf("scph5500.bin", "scph5501.bin", "scph5502.bin", "scph1001.bin", "psxonpsp660.bin")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                        requiredFiles = "scph5501.bin",
                        detail = if (found != null) {
                            "Found ${found.name} in RetroArch/system"
                        } else {
                            "Not found in /RetroArch/system/ (if using DuckStation, import BIOS inside DuckStation)"
                        }
                    )
                }
                "segacd" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(retroArchSystemDir),
                        setOf("bios_cd_u.bin", "bios_cd_e.bin", "bios_cd_j.bin")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                        requiredFiles = "bios_CD_U/E/J.bin",
                        detail = if (found != null) "Found ${found.name}" else "Missing in /RetroArch/system/"
                    )
                }
                "saturn" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(retroArchSystemDir, File(retroArchSystemDir, "yabasanshiro")),
                        setOf("sega_101.bin", "mpr-17933.bin", "saturn_bios.bin")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                        requiredFiles = "sega_101.bin / mpr-17933.bin",
                        detail = if (found != null) "Found ${found.name}" else "Missing in /RetroArch/system/"
                    )
                }
                "3do" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(retroArchSystemDir),
                        setOf("panafz10.bin", "panafz1.bin", "panafz10-norsa.bin", "goldstar.bin")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                        requiredFiles = "panafz10.bin",
                        detail = if (found != null) "Found ${found.name}" else "Missing in /RetroArch/system/"
                    )
                }
                "pcenginecd" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(retroArchSystemDir),
                        setOf("syscard3.pce", "syscard2.pce", "syscard1.pce")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.MISSING,
                        requiredFiles = "syscard3.pce",
                        detail = if (found != null) "Found ${found.name}" else "Missing in /RetroArch/system/"
                    )
                }
                "dreamcast" -> {
                    val found = findFirstFileIgnoreCase(
                        listOf(File(retroArchSystemDir, "dc"), retroArchSystemDir),
                        setOf("dc_boot.bin")
                    )
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "dc_boot.bin (optional)",
                        detail = if (found != null) "Found ${found.name}" else "HLE BIOS built-in; add dc_boot.bin to /RetroArch/system/dc/ for full compatibility"
                    )
                }
                "ps2" -> {
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "scph*.bin",
                        detail = "Managed inside NetherSX2 (private app storage)"
                    )
                }
                "n3ds" -> {
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "Decrypted .3ds / aes_keys.txt",
                        detail = "Managed inside Azahar (decrypted ROMs work out of the box)"
                    )
                }
                "nds" -> {
                    val found = findFirstFileIgnoreCase(listOf(retroArchSystemDir), setOf("bios7.bin"))
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (found != null) BiosCheckState.FOUND else BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "FreeBIOS (built-in)",
                        detail = if (found != null) "DS BIOS found in RetroArch/system" else "Standalone melonDS uses built-in FreeBIOS (no files required)"
                    )
                }
                "switch" -> {
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "prod.keys + Firmware",
                        detail = "Install prod.keys & Switch firmware inside Eden / Switch emulator"
                    )
                }
                "wiiu" -> {
                    val hasEncrypted = games.any { File(it.filePath).extension.lowercase() in setOf("wud", "wux") }
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = if (hasEncrypted) BiosCheckState.MISSING else BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = if (hasEncrypted) "keys.txt" else ".wua (no keys needed)",
                        detail = if (hasEncrypted) "Encrypted .wud/.wux found — import keys.txt in Cemu or use .wua" else "Managed inside Cemu"
                    )
                }
                "ps3" -> {
                    results += PlatformBiosStatus(
                        platformId = platform.id,
                        platformShortName = platform.shortName,
                        state = BiosCheckState.EMULATOR_MANAGED,
                        requiredFiles = "PS3UPDAT.PUP",
                        detail = "Install official PS3 firmware inside RPCSX / aPS3e"
                    )
                }
            }
        }
        return results
    }

    private fun hasAnyFileIgnoreCase(dirs: List<File>, lowerNames: Set<String>): Boolean {
        return findFirstFileIgnoreCase(dirs, lowerNames) != null
    }

    private fun findFirstFileIgnoreCase(dirs: List<File>, lowerNames: Set<String>): File? {
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val match = dir.listFiles()?.firstOrNull { f ->
                f.isFile && f.length() > 0L && f.name.lowercase() in lowerNames
            }
            if (match != null) return match
        }
        return null
    }
}
