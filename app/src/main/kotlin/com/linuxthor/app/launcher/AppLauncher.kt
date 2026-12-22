package com.linuxthor.app.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.Display
import com.linuxthor.app.data.InstalledAppInfo

/**
 * Discovers and launches installed Android applications for the Desktop / Apps grid.
 */
object AppLauncher {

    fun loadInstalledApps(context: Context, pinnedPackages: List<String>): List<InstalledAppInfo> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val pinnedSet = pinnedPackages.toSet()

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val apps = resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPkg) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isPriority = pkg in pinnedSet || isKnownGamingTool(pkg, label)
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in pinnedSet }
                    .thenByDescending { it.isPriority }
                    .thenBy { it.label.lowercase() }
            )

        return apps
    }

    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int = 128): Bitmap? {
        return runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToBitmap(drawable, sizePx)
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun launchApp(
        context: Context,
        packageName: String,
        targetDisplayId: Int = Display.DEFAULT_DISPLAY
    ): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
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

    /** Opens an HTTPS URL in the browser on [targetDisplayId] (e.g. bottom screen during gameplay). */
    fun openUrlOnDisplay(
        context: Context,
        url: String,
        targetDisplayId: Int = Display.DEFAULT_DISPLAY
    ): Boolean {
        if (!url.startsWith("https://")) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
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

    private fun isKnownGamingTool(pkg: String, label: String): Boolean {
        val lower = "$pkg $label".lowercase()
        val keywords = listOf(
            "gamenative", "obtainium", "retroarch", "azahar", "melonds",
            "dolphin", "ppsspp", "aethersx2", "nethersx2", "cemu",
            "moonlight", "artemis", "steam", "winlator", "gamehub", "eden"
        )
        return keywords.any { it in lower }
    }
}
