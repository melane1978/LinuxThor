package com.linuxthor.app.data

import android.content.Context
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
    }
}
