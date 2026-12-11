package com.linuxthor.app.data

import android.content.Context
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists LinuxThor settings, favorites, recent games, and per-game emulator overrides.
 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("linuxthor_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): UserSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return defaultSettings()
        return runCatching {
            val loaded = json.decodeFromString<UserSettings>(raw)
            if (loaded.romRootPaths.isEmpty()) {
                loaded.copy(romRootPaths = RomScanner.detectDefaultRomRoots())
            } else {
                loaded
            }
        }.getOrElse { defaultSettings() }
    }

    fun save(settings: UserSettings) {
        val encoded = json.encodeToString(settings)
        prefs.edit().putString(KEY_SETTINGS, encoded).apply()
    }

    private fun defaultSettings(): UserSettings {
        return UserSettings(romRootPaths = RomScanner.detectDefaultRomRoots())
    }

    companion object {
        private const val KEY_SETTINGS = "user_settings_v3"
        const val BACKUP_FILE_NAME = "linuxthor_backup.json"

        private val backupJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }

        /**
         * Resolves the best writable target path for settings backup (preferring the primary ROMs folder).
         */
        fun resolveBackupTargetFile(romRoots: List<String>, fallbackDir: File): File {
            for (root in romRoots) {
                val dir = File(root)
                if (dir.exists() && dir.isDirectory && dir.canWrite()) {
                    return File(dir, BACKUP_FILE_NAME)
                }
            }
            return File(fallbackDir, BACKUP_FILE_NAME)
        }

        /**
         * Finds an existing settings backup file across configured ROM roots or app fallback directory.
         */
        fun findExistingBackupFile(romRoots: List<String>, fallbackDir: File): File? {
            for (root in romRoots) {
                val candidate = File(root, BACKUP_FILE_NAME)
                if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                    return candidate
                }
            }
            val fallback = File(fallbackDir, BACKUP_FILE_NAME)
            return fallback.takeIf { it.exists() && it.isFile && it.canRead() }
        }

        /**
         * Writes settings atomically to disk via a temporary sibling file.
         */
        fun exportSettingsToFile(settings: UserSettings, targetFile: File): Result<File> {
            return runCatching {
                targetFile.parentFile?.mkdirs()
                val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                tmp.writeText(backupJson.encodeToString(settings))
                if (!tmp.renameTo(targetFile)) {
                    targetFile.writeText(tmp.readText())
                    runCatching { tmp.delete() }
                }
                targetFile
            }
        }

        /**
         * Loads settings from a JSON backup file, preserving a safe ROM root fallback if blank.
         */
        fun importSettingsFromFile(sourceFile: File): Result<UserSettings> {
            return runCatching {
                if (!sourceFile.exists() || !sourceFile.isFile) {
                    error("Backup file not found")
                }
                val parsed = backupJson.decodeFromString<UserSettings>(sourceFile.readText())
                if (parsed.romRootPaths.isEmpty()) {
                    parsed.copy(romRootPaths = RomScanner.detectDefaultRomRoots())
                } else {
                    parsed
                }
            }
        }
    }
}
