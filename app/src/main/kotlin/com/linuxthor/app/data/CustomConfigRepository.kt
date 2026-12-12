package com.linuxthor.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * User-editable JSON schema stored at <ROMs>/linuxthor_custom.json so new emulators
 * and future console platforms can be added without rebuilding the app.
 */
@Serializable
data class CustomThorConfig(
    val customEmulators: List<CustomEmulatorConfig> = emptyList(),
    val customPlatforms: List<CustomPlatformConfig> = emptyList()
)

@Serializable
data class CustomEmulatorConfig(
    val platformId: String,
    val id: String,
    val displayName: String,
    val packageName: String,
    val activityClass: String? = null,
    val retroArchCore: String? = null,
    val builtInLibretro: Boolean = false,
    val intentAction: String? = null,
    val romExtraKey: String? = null,
    val uriExtraKey: String? = null,
    val extraParams: Map<String, String> = emptyMap()
) {
    fun toEmulatorOption(): EmulatorOption {
        val mode = when {
            builtInLibretro -> EmulatorLaunchMode.BUILT_IN_LIBRETRO
            !retroArchCore.isNullOrBlank() -> EmulatorLaunchMode.RETROARCH
            !activityClass.isNullOrBlank() ||
                !intentAction.isNullOrBlank() ||
                !romExtraKey.isNullOrBlank() ||
                !uriExtraKey.isNullOrBlank() ||
                extraParams.isNotEmpty() -> EmulatorLaunchMode.CUSTOM_INTENT
            else -> EmulatorLaunchMode.GENERIC_VIEW
        }
        return EmulatorOption(
            id = id,
            displayName = displayName,
            packageNames = if (builtInLibretro) emptyList() else listOf(packageName),
            activityClass = activityClass,
            retroArchCore = retroArchCore,
            launchMode = mode,
            intentAction = intentAction,
            romExtraKey = romExtraKey,
            uriExtraKey = uriExtraKey,
            extraParams = extraParams,
            isCustom = true
        )
    }
}

@Serializable
data class CustomPlatformConfig(
    val id: String,
    val shortName: String,
    val fullName: String,
    val folderAliases: List<String>,
    val extensions: List<String>,
    val libretroSystemName: String = "",
    val accentColorHex: String = "#38BDF8",
    val isDualScreen: Boolean = false,
    val requiresBiosHint: String? = null,
    val emulators: List<CustomEmulatorConfig> = emptyList()
) {
    fun toPlatformSpec(): PlatformSpec {
        val parsedColor = parseHexColor(accentColorHex)
        return PlatformSpec(
            id = id.trim().lowercase(),
            shortName = shortName.trim().ifBlank { id.uppercase() },
            fullName = fullName.trim().ifBlank { shortName },
            folderAliases = folderAliases.map { it.trim().lowercase() }.filter { it.isNotBlank() }
                .ifEmpty { listOf(id.trim().lowercase()) },
            extensions = extensions.map { it.trim().trimStart('.').lowercase() }.filter { it.isNotBlank() }.toSet(),
            accentColorHex = parsedColor,
            libretroSystemName = libretroSystemName.ifBlank { fullName },
            isDualScreen = isDualScreen,
            requiresBiosHint = requiresBiosHint,
            emulators = emulators.map { it.toEmulatorOption() }
        )
    }

    private fun parseHexColor(hex: String): Long {
        val cleaned = hex.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        return when (cleaned.length) {
            6 -> cleaned.toLongOrNull(16)?.or(0xFF000000L) ?: 0xFF38BDF8L
            8 -> cleaned.toLongOrNull(16) ?: 0xFF38BDF8L
            else -> 0xFF38BDF8L
        }
    }
}

/**
 * Reads and writes <ROMs>/linuxthor_custom.json for future-proof emulator and platform overrides.
 */
object CustomConfigRepository {

    const val FILE_NAME = "linuxthor_custom.json"

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun resolveConfigFile(romRoots: List<String>, fallbackDir: File? = null): File {
        val existing = romRoots
            .map { File(it, FILE_NAME) }
            .firstOrNull { it.exists() && it.isFile }
        if (existing != null) return existing
        val primaryRoot = romRoots.firstOrNull()?.takeIf { it.isNotBlank() }
        if (primaryRoot != null) {
            return File(primaryRoot, FILE_NAME)
        }
        return if (fallbackDir != null) {
            File(fallbackDir, FILE_NAME)
        } else {
            File("/storage/emulated/0/ROMs", FILE_NAME)
        }
    }

    fun load(romRoots: List<String>, fallbackDir: File? = null): CustomThorConfig {
        val primary = resolveConfigFile(romRoots, fallbackDir)
        if (primary.exists() && primary.canRead()) {
            val parsed = runCatching {
                json.decodeFromString<CustomThorConfig>(primary.readText())
            }.getOrNull()
            if (parsed != null) return parsed
        }
        val fallbackFile = fallbackDir?.let { File(it, FILE_NAME) }
        if (fallbackFile != null && fallbackFile.exists() && fallbackFile.canRead()) {
            return runCatching {
                json.decodeFromString<CustomThorConfig>(fallbackFile.readText())
            }.getOrElse { CustomThorConfig() }
        }
        return CustomThorConfig()
    }

    fun parseJson(rawJson: String): CustomThorConfig {
        return json.decodeFromString<CustomThorConfig>(rawJson)
    }

    fun save(romRoots: List<String>, config: CustomThorConfig, fallbackDir: File? = null): File? {
        val encoded = json.encodeToString(config)
        val primary = resolveConfigFile(romRoots, fallbackDir)
        val primarySaved = runCatching {
            primary.parentFile?.mkdirs()
            primary.writeText(encoded)
            primary
        }.getOrNull()

        // Also mirror to app-private storage so custom bindings persist even if external ROM storage is read-only
        val fallbackSaved = fallbackDir?.let { dir ->
            val fallbackFile = File(dir, FILE_NAME)
            if (fallbackFile.absolutePath == primary.absolutePath) {
                primarySaved
            } else {
                runCatching {
                    dir.mkdirs()
                    fallbackFile.writeText(encoded)
                    fallbackFile
                }.getOrNull()
            }
        }
        return primarySaved ?: fallbackSaved
    }

    /**
     * Ensures a readable starter template exists on storage when the user taps "Reload JSON".
     */
    fun ensureTemplateFile(romRoots: List<String>, fallbackDir: File? = null): File? {
        val file = resolveConfigFile(romRoots, fallbackDir)
        if (file.exists()) return file
        return save(romRoots, CustomThorConfig(), fallbackDir)
    }

    fun addOrUpdateEmulator(
        romRoots: List<String>,
        entry: CustomEmulatorConfig,
        fallbackDir: File? = null
    ): CustomThorConfig {
        val current = load(romRoots, fallbackDir)
        val filtered = current.customEmulators.filterNot {
            it.platformId.equals(entry.platformId, ignoreCase = true) && it.id == entry.id
        }
        val updated = current.copy(customEmulators = filtered + entry)
        save(romRoots, updated, fallbackDir)
        return updated
    }

    fun removeEmulator(
        romRoots: List<String>,
        platformId: String,
        emulatorId: String,
        fallbackDir: File? = null
    ): CustomThorConfig {
        val current = load(romRoots, fallbackDir)
        val updated = current.copy(
            customEmulators = current.customEmulators.filterNot {
                it.platformId.equals(platformId, ignoreCase = true) && it.id == emulatorId
            }
        )
        save(romRoots, updated, fallbackDir)
        return updated
    }
}
