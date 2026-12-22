package com.linuxthor.app.data

import kotlinx.serialization.Serializable

/**
 * Built-in Linux visual themes selectable in Personalization.
 */
@Serializable
enum class LinuxThemePreset(
    val displayName: String,
    val promptUser: String,
    val accentHex: Long,
    val secondaryAccentHex: Long,
    val badgeText: String
) {
    THOR_EDITION("Linux OS // Thor", "tux@ayn-thor", 0xFF38BDF8, 0xFFF97316, "THOR"),
    BAZZITE("Bazzite", "melane@bazzite", 0xFFA855F7, 0xFF38BDF8, "BAZZITE"),
    TERMINAL("Terminal / Matrix", "tux@tty1", 0xFF22C55E, 0xFF4ADE80, "TTY1"),
    KDE_FEDORA("KDE / Fedora", "melane@fedora", 0xFF38BDF8, 0xFF60A5FA, "PLASMA"),
    UBUNTU("Ubuntu", "melane@ubuntu", 0xFFF97316, 0xFFFB923C, "UBUNTU"),
    TUX_GOLD("Tux Gold", "tux@kernel", 0xFFFACC15, 0xFF38BDF8, "KERNEL")
}

@Serializable
enum class SurfaceStyle(val label: String) {
    SOLID_OLED("Solid OLED"),
    GLASS("Glass")
}

@Serializable
enum class GameLayoutMode(val label: String) {
    CAROUSEL("Carousel"),
    GRID("Grid")
}

enum class GameSortMode(val label: String) {
    TITLE_ASC("A-Z"),
    RECENT("Recent"),
    SIZE_DESC("Largest"),
    PLAY_TIME_DESC("Most Played");

    fun next(): GameSortMode = entries[(ordinal + 1) % entries.size]
}

/**
 * Bottom screen Cocoon-style pods.
 */
enum class BottomPod(val label: String, val cmdHint: String) {
    HOME("Desktop", "./start_game"),
    CONSOLES("Consoles", "ls /roms"),
    FAVORITES("Favs", "cat ~/.fav"),
    RECENT("Recent", "history"),
    SEARCH("Search", "grep -i"),
    SETTINGS("Settings", "sudo cfg")
}

/**
 * Defines how an emulator launches a ROM via Android Intent.
 */
data class EmulatorOption(
    val id: String,
    val displayName: String,
    val packageNames: List<String>,
    val activityClass: String? = null,
    val retroArchCore: String? = null,
    val launchMode: EmulatorLaunchMode = EmulatorLaunchMode.GENERIC_VIEW,
    val intentAction: String? = null,
    val romExtraKey: String? = null,
    val uriExtraKey: String? = null,
    val extraParams: Map<String, String> = emptyMap(),
    val isCustom: Boolean = false,
    val isRecommended: Boolean = false,
    val recommendationReason: String? = null,
    val downloadUrl: String? = null,
    val githubRepo: String? = null
)

enum class EmulatorLaunchMode {
    BUILT_IN_LIBRETRO,
    RETROARCH,
    AZAHAR,
    MELONDS,
    DOLPHIN,
    PPSSPP,
    NETHERSX2,
    DUCKSTATION,
    CEMU,
    GENERIC_VIEW,
    CUSTOM_INTENT
}

/**
 * Static definition of a supported console platform.
 */
data class PlatformSpec(
    val id: String,
    val shortName: String,
    val fullName: String,
    val folderAliases: List<String>,
    val extensions: Set<String>,
    val accentColorHex: Long,
    val libretroSystemName: String,
    val isDualScreen: Boolean = false,
    val requiresBiosHint: String? = null,
    val emuGenWikiSlug: String? = null,
    val emulators: List<EmulatorOption>
) {
    /**
     * Returns the curated recommended emulator for this platform, falling back to the first built-in option.
     */
    fun recommendedEmulator(): EmulatorOption? =
        emulators.firstOrNull { it.isRecommended }
            ?: emulators.firstOrNull { !it.isCustom }
            ?: emulators.firstOrNull()

    /**
     * Picks the best installed emulator for this platform, preferring the recommended option when installed.
     */
    fun bestInstalledEmulator(isInstalled: (EmulatorOption) -> Boolean): EmulatorOption? {
        val recommended = recommendedEmulator()
        if (recommended != null && isInstalled(recommended)) return recommended
        return emulators.firstOrNull(isInstalled)
    }

    /**
     * Direct EmuGen Wiki page for this platform's emulators.
     */
    fun emuGenWikiUrl(): String =
        if (!emuGenWikiSlug.isNullOrBlank()) {
            "https://emulation.gametechwiki.com/index.php/$emuGenWikiSlug"
        } else {
            "https://emulation.gametechwiki.com/index.php/Main_Page"
        }

    /**
     * Top r/EmulationOnAndroid threads from the past year for this platform.
     */
    fun redditSearchUrl(): String {
        val encoded = java.net.URLEncoder.encode("best $shortName emulator", "UTF-8")
        return "https://www.reddit.com/r/EmulationOnAndroid/search/?q=$encoded&restrict_sr=1&sort=top&t=year"
    }
}

/**
 * A discovered ROM file belonging to a platform.
 */
data class GameItem(
    val id: String,
    val platformId: String,
    val filePath: String,
    val fileName: String,
    val cleanTitle: String,
    val fileSizeBytes: Long
)

/**
 * An installed Android app shown in the Apps pod.
 */
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isPriority: Boolean
)

/**
 * Persistent user configuration matching Cocoon + LinuxThor features.
 */
@Serializable
data class UserSettings(
    val romRootPaths: List<String> = emptyList(),
    val themePreset: LinuxThemePreset = LinuxThemePreset.THOR_EDITION,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.GLASS,
    val layoutMode: GameLayoutMode = GameLayoutMode.CAROUSEL,
    val gameSortMode: GameSortMode = GameSortMode.TITLE_ASC,
    val singleScreenMode: Boolean = false,
    val nowPlayingBottomScreen: Boolean = true,
    val hideDuplicateRoms: Boolean = true,
    val uiClickSoundsEnabled: Boolean = false,
    val hapticsEnabled: Boolean = false,
    val bgmEnabled: Boolean = false,
    val bgmFilePath: String? = null,
    val customWallpaperPath: String? = null,
    val favoriteGameIds: Set<String> = emptySet(),
    val hiddenGameIds: Set<String> = emptySet(),
    val recentGameIds: List<String> = emptyList(),
    val pinnedAppPackages: List<String> = listOf(
        "app.gamenative",
        "org.azahar_emu.azahar",
        "me.magnum.melonds",
        "org.dolphinemu.dolphinemu",
        "dev.imranr.obtainium"
    ),
    val platformEmulatorOverrides: Map<String, String> = emptyMap(),
    val gameEmulatorOverrides: Map<String, String> = emptyMap(),
    val playTimeSecondsByGameId: Map<String, Long> = emptyMap()
)
