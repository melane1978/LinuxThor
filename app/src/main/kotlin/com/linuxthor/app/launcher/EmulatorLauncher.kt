package com.linuxthor.app.launcher

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.view.Display
import androidx.core.content.FileProvider
import com.linuxthor.app.data.EmulatorLaunchMode
import com.linuxthor.app.data.EmulatorOption
import com.linuxthor.app.data.GameItem
import java.io.File

sealed class LaunchResult {
    data class Success(val message: String) : LaunchResult()
    data class Error(val message: String) : LaunchResult()
}

/**
 * Resolves installed emulator packages and launches ROMs with emulator-specific Android Intents.
 */
object EmulatorLauncher {

    fun findInstalledPackage(context: Context, option: EmulatorOption): String? {
        val pm = context.packageManager
        for (pkg in option.packageNames) {
            if (isPackageInstalled(pm, pkg)) return pkg
        }
        return null
    }

    fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launch(context: Context, game: GameItem, option: EmulatorOption): LaunchResult {
        val romFile = File(game.filePath)
        if (!romFile.exists()) {
            return LaunchResult.Error("ROM file not found: ${game.fileName}")
        }

        val pkg = findInstalledPackage(context, option)
            ?: return LaunchResult.Error("${option.displayName} is not installed on this device.")

        val safUri = buildExternalDocumentUri(romFile)
        val contentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", romFile)
        }.getOrNull()

        val primaryIntent = when (option.launchMode) {
            EmulatorLaunchMode.RETROARCH -> buildRetroArchIntent(context, pkg, option, romFile)
            EmulatorLaunchMode.AZAHAR -> buildAzaharIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.MELONDS -> buildMelonDsIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.DOLPHIN -> buildDolphinIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.PPSSPP -> buildPpssppIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.NETHERSX2 -> buildNetherSx2Intent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.CEMU -> buildGenericViewIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.GENERIC_VIEW -> buildGenericViewIntent(pkg, romFile, safUri ?: contentUri)
            EmulatorLaunchMode.CUSTOM_INTENT -> buildCustomIntent(context, pkg, option, romFile, safUri ?: contentUri)
        }

        // Try emulator-specific direct launch first
        if (tryStartActivity(context, primaryIntent, pkg, contentUri)) {
            return LaunchResult.Success("Launching ${game.cleanTitle} in ${option.displayName}")
        }

        // Fallback 1: generic ACTION_VIEW with content:// URI targeting the emulator package
        val fallbackView = buildGenericViewIntent(pkg, romFile, safUri ?: contentUri)
        if (tryStartActivity(context, fallbackView, pkg, contentUri)) {
            return LaunchResult.Success("Launching ${game.cleanTitle} in ${option.displayName}")
        }

        // Fallback 2: open the emulator app directly so the user can pick the game inside it
        val launchApp = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launchApp != null && tryStartActivity(context, launchApp, pkg, null)) {
            return LaunchResult.Success("Opened ${option.displayName} (select ${game.cleanTitle} inside)")
        }

        return LaunchResult.Error("Could not start ${option.displayName}. Open it once manually to grant folder access.")
    }

    private fun buildRetroArchIntent(
        context: Context,
        pkg: String,
        option: EmulatorOption,
        romFile: File
    ): Intent {
        val coreName = option.retroArchCore ?: ""
        val corePath = "/data/data/$pkg/cores/$coreName"
        val externalStorage = Environment.getExternalStorageDirectory().absolutePath
        val configPath = "$externalStorage/Android/data/$pkg/files/retroarch.cfg"

        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(
                pkg,
                option.activityClass ?: "com.retroarch.browser.retroactivity.RetroActivityFuture"
            )
            putExtra("ROM", romFile.absolutePath)
            putExtra("LIBRETRO", corePath)
            putExtra("CONFIGFILE", configPath)
            putExtra("DATADIR", "/data/data/$pkg")
            putExtra("SDCARD", externalStorage)
            putExtra("EXTERNAL", "$externalStorage/Android/data/$pkg/files")
            runCatching {
                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                putExtra("APK", appInfo.sourceDir)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }

    private fun buildAzaharIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "org.citra.citra_emu.activities.EmulationActivity")
            data = uri
            putExtra("SelectedGame", romFile.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildMelonDsIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "me.magnum.melonds.ui.emulator.EmulatorActivity")
            data = uri
            putExtra("PATH", romFile.absolutePath)
            putExtra("uri", uri.toString())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildDolphinIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, "org.dolphinemu.dolphinemu.ui.main.MainActivity")
            putExtra("AutoStartFile", targetUri?.toString() ?: romFile.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildPpssppIntent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            component = ComponentName(pkg, "org.ppsspp.ppsspp.PpssppActivity")
            data = uri
            putExtra("org.ppsspp.ppsspp.Shortcuts", romFile.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildNetherSx2Intent(pkg: String, romFile: File, targetUri: Uri?): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, "xyz.aethersx2.android.EmulationActivity")
            putExtra("bootPath", romFile.absolutePath)
            targetUri?.let { putExtra("bootUri", it.toString()) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Builds the Android ExternalStorageProvider SAF document URI expected by
     * standalone emulators like Azahar, Dolphin, melonDS, and PPSSPP on Android 13+.
     */
    private fun buildExternalDocumentUri(file: File): Uri? {
        val path = file.absolutePath
        val primaryPrefix = "/storage/emulated/0/"
        val storagePrefix = "/storage/"
        val docId = when {
            path.startsWith(primaryPrefix) -> "primary:${path.removePrefix(primaryPrefix)}"
            path.startsWith(storagePrefix) -> {
                val rest = path.removePrefix(storagePrefix)
                val slash = rest.indexOf('/')
                if (slash <= 0) return null
                "${rest.substring(0, slash)}:${rest.substring(slash + 1)}"
            }
            else -> return null
        }
        return Uri.parse("content://com.android.externalstorage.documents/document/${Uri.encode(docId)}")
    }

    private fun buildGenericViewIntent(pkg: String, romFile: File, contentUri: Uri?): Intent {
        val uri = contentUri ?: Uri.fromFile(romFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setPackage(pkg)
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Flexible Intent builder for user-defined future emulators from linuxthor_custom.json.
     * Supports arbitrary Activity components, ROM path extras, SAF URI extras, or RetroArch cores.
     */
    private fun buildCustomIntent(
        context: Context,
        pkg: String,
        option: EmulatorOption,
        romFile: File,
        targetUri: Uri?
    ): Intent {
        if (!option.retroArchCore.isNullOrBlank()) {
            return buildRetroArchIntent(context, pkg, option, romFile)
        }
        val action = option.intentAction?.takeIf { it.isNotBlank() } ?: Intent.ACTION_VIEW
        val uri = targetUri ?: Uri.fromFile(romFile)
        return Intent(action).apply {
            if (!option.activityClass.isNullOrBlank()) {
                component = ComponentName(pkg, option.activityClass)
            } else {
                setPackage(pkg)
            }
            if (!option.romExtraKey.isNullOrBlank()) {
                putExtra(option.romExtraKey, romFile.absolutePath)
            }
            if (!option.uriExtraKey.isNullOrBlank()) {
                putExtra(option.uriExtraKey, uri.toString())
            }
            // Attach URI as Intent data when using ACTION_VIEW (or when no explicit extra key was provided)
            if (action == Intent.ACTION_VIEW || (option.romExtraKey.isNullOrBlank() && option.uriExtraKey.isNullOrBlank())) {
                setDataAndType(uri, "*/*")
            }
            option.extraParams.forEach { (k, v) ->
                putExtra(k, v)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun tryStartActivity(
        context: Context,
        intent: Intent,
        targetPkg: String,
        contentUri: Uri?
    ): Boolean {
        return try {
            if (contentUri != null) {
                context.grantUriPermission(
                    targetPkg,
                    contentUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            // Always target the primary 6" top display even when launched via touch on the bottom screen
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
            try {
                context.startActivity(intent, options.toBundle())
            } catch (_: Exception) {
                context.startActivity(intent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
