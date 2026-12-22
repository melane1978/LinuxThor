package com.linuxthor.app.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class SaveBackupResult(
    val archiveFile: File,
    val saveFileCount: Int,
    val totalBytes: Long,
    val usedSdCard: Boolean
)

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

        /**
         * Resolves a writable ZIP destination for full settings + Thor Engine save backups,
         * preferring a removable microSD card under /storage/<VOLUME>/LinuxThorBackup/.
         */
        fun resolveSdBackupZipFile(
            romRoots: List<String>,
            fallbackDir: File,
            storageRoot: File = File("/storage")
        ): Pair<File, Boolean> {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val fileName = "linuxthor-saves-$stamp.zip"

            // Prefer mounted removable microSD card if writable
            val sdDir = storageRoot.listFiles()
                ?.firstOrNull { dir ->
                    dir.isDirectory &&
                        dir.name != "emulated" &&
                        dir.name != "self" &&
                        dir.canWrite()
                }
            if (sdDir != null) {
                val backupDir = File(sdDir, "LinuxThorBackup")
                if (backupDir.exists() || backupDir.mkdirs()) {
                    return File(backupDir, fileName) to true
                }
            }

            // Fallback to primary ROMs root
            for (root in romRoots) {
                val dir = File(root)
                if (dir.exists() && dir.isDirectory && dir.canWrite()) {
                    val backupDir = File(dir, "LinuxThorBackup")
                    if (backupDir.exists() || backupDir.mkdirs()) {
                        return File(backupDir, fileName) to false
                    }
                }
            }
            return File(fallbackDir, fileName) to false
        }

        /**
         * Bundles UserSettings JSON and all Thor Engine save/state files (.srm/.state)
         * into a single atomic ZIP archive.
         */
        fun exportSavesAndSettingsZip(
            settings: UserSettings,
            thorSavesDir: File,
            targetZipFile: File,
            usedSdCard: Boolean
        ): Result<SaveBackupResult> {
            return runCatching {
                targetZipFile.parentFile?.mkdirs()
                val tmp = File(targetZipFile.parentFile, "${targetZipFile.name}.tmp")
                var saveCount = 0
                try {
                    ZipOutputStream(FileOutputStream(tmp)).use { zos ->
                        // 1. Include settings JSON (favorites, play time, overrides, pinned apps)
                        zos.putNextEntry(ZipEntry(BACKUP_FILE_NAME))
                        zos.write(backupJson.encodeToString(settings).toByteArray(Charsets.UTF_8))
                        zos.closeEntry()

                        // 2. Include all Thor Engine SRAM & save state files
                        if (thorSavesDir.exists() && thorSavesDir.isDirectory) {
                            thorSavesDir.walkTopDown()
                                .filter { it.isFile && it.length() > 0L }
                                .sortedBy { it.relativeTo(thorSavesDir).path }
                                .forEach { saveFile ->
                                    val rel = saveFile.relativeTo(thorSavesDir).path.replace('\\', '/')
                                    zos.putNextEntry(ZipEntry("thor_saves/$rel"))
                                    saveFile.inputStream().use { it.copyTo(zos) }
                                    zos.closeEntry()
                                    saveCount++
                                }
                        }
                    }
                    if (targetZipFile.exists()) targetZipFile.delete()
                    if (!tmp.renameTo(targetZipFile)) {
                        tmp.copyTo(targetZipFile, overwrite = true)
                        tmp.delete()
                    }
                } catch (e: Exception) {
                    runCatching { tmp.delete() }
                    throw e
                }
                SaveBackupResult(
                    archiveFile = targetZipFile,
                    saveFileCount = saveCount,
                    totalBytes = targetZipFile.length(),
                    usedSdCard = usedSdCard
                )
            }
        }
    }
}
