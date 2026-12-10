package com.linuxthor.app.data

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight MAME short-name (e.g. "mslug.zip") to full Libretro game title lookup
 * backed by the bundled mame_names.tsv asset.
 */
object MameNameCatalog {

    private val loaded = AtomicBoolean(false)
    @Volatile
    private var shortToFull: Map<String, String> = emptyMap()

    fun ensureLoaded(context: Context) {
        if (loaded.get()) return
        synchronized(this) {
            if (loaded.get()) return
            val map = HashMap<String, String>(10_000)
            runCatching {
                context.assets.open("mame_names.tsv").use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            val tab = line.indexOf('\t')
                            if (tab > 0 && tab < line.lastIndex) {
                                val shortName = line.substring(0, tab).trim().lowercase()
                                val fullTitle = line.substring(tab + 1).trim()
                                if (shortName.isNotEmpty() && fullTitle.isNotEmpty()) {
                                    map[shortName] = fullTitle
                                }
                            }
                            line = reader.readLine()
                        }
                    }
                }
            }
            shortToFull = map
            loaded.set(true)
        }
    }

    /**
     * Allows unit tests to inject a small custom mapping without Android assets.
     */
    internal fun setForTesting(entries: Map<String, String>) {
        shortToFull = entries.mapKeys { it.key.lowercase() }
        loaded.set(true)
    }

    /**
     * Returns the full Libretro/MAME title (including region tag, e.g. "Air Gallet (USA)")
     * for a MAME ROM filename such as "agalletu.zip".
     */
    fun resolveFullName(fileName: String): String? {
        val base = fileName.substringBeforeLast('.', fileName).trim().lowercase()
        return shortToFull[base]
    }

    /**
     * Returns a clean display title (without parenthesized region/set tags) for a MAME ROM.
     */
    fun resolveCleanTitle(fileName: String): String? {
        val full = resolveFullName(fileName) ?: return null
        // Append dummy extension so RomScanner.cleanTitle does not strip dots inside titles like "Mr. Do!"
        return RomScanner.cleanTitle("$full.rom")
    }
}
