package com.linuxthor.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.linuxthor.app.state.ControlScreen
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.TopScreen
import com.linuxthor.app.ui.theme.LinuxThorTheme
import java.io.File

/**
 * Main launcher activity running on the AYN Thor's primary 6" display,
 * managing physical gamepad input and coordinating the standalone
 * [SecondaryActivity] on the bottom 3.92" AMOLED display.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: ThorViewModel
        get() = (application as LinuxThorApplication).sharedViewModel

    private lateinit var displayManager: DisplayManager
    private val gamepadController = GamepadNavigationController()

    private val wallpaperPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val localPath = copyPickedFile(uri, "custom_wallpaper")
        if (localPath != null) viewModel.setCustomWallpaperPath(localPath)
    }

    private val bgmPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val localPath = copyPickedFile(uri, "custom_bgm")
        if (localPath != null) viewModel.setBgmFilePath(localPath)
    }

    private val romFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@registerForActivityResult
        val resolved = resolveTreeUriToPath(uri)
        if (resolved != null) {
            viewModel.addRomRootPath(resolved)
        } else {
            viewModel.postStatus("Could not resolve folder path. Ensure All Files Access is granted.")
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = syncSecondaryDisplay()
        override fun onDisplayRemoved(displayId: Int) = syncSecondaryDisplay()
        override fun onDisplayChanged(displayId: Int) = syncSecondaryDisplay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()

        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, null)

        // Never accidentally close the launcher on Back / B press
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                gamepadController.handleBackNavigation(viewModel, isSecondaryDisplay = false)
            }
        })

        setContent {
            val state by viewModel.uiState.collectAsState()

            LaunchedEffect(state.settings.singleScreenMode) {
                syncSecondaryDisplay()
            }

            LinuxThorTheme(
                preset = state.settings.themePreset,
                surfaceStyle = state.settings.surfaceStyle
            ) {
                TopScreen(
                    state = state,
                    viewModel = viewModel,
                    onRequestStoragePermission = ::openAllFilesPermissionSettings,
                    onPickWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                    onPickBgm = { bgmPicker.launch(arrayOf("audio/*")) },
                    onPickRomFolder = { romFolderPicker.launch(null) },
                    onOpenHomeSettings = ::openDefaultHomeSettings
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        viewModel.onResumeActivity()
        syncSecondaryDisplay()
    }

    override fun onPause() {
        super.onPause()
        // Keep SecondaryActivity alive on display 2 so it switches to Now Playing
        // instead of falling back to the stock AYN launcher when a game starts on top.
        viewModel.onPauseActivity()
    }

    override fun onDestroy() {
        displayManager.unregisterDisplayListener(displayListener)
        super.onDestroy()
    }

    /**
     * Intercepts physical gamepad & Back/B events at the dispatch level so they work
     * consistently across all menus, dialogs, and both top/bottom displays.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (gamepadController.handleKeyEvent(event, viewModel, isSecondaryDisplay = false)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.actionMasked == MotionEvent.ACTION_DOWN) {
            viewModel.setControlScreen(ControlScreen.TOP)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && gamepadController.handleMotionEvent(event, viewModel, isSecondaryDisplay = false)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun syncSecondaryDisplay() {
        val secondary = findSecondaryDisplay()
        viewModel.setSecondaryDisplayConnected(secondary != null)

        val singleScreen = viewModel.uiState.value.settings.singleScreenMode
        if (secondary == null || singleScreen) {
            SecondaryActivity.finishIfRunning()
            return
        }

        if (SecondaryActivity.isResumedOnDisplay(secondary.displayId)) {
            return
        }

        // Only auto-bring SecondaryActivity to front while MainActivity is active on top
        if (!viewModel.uiState.value.topScreenResumed) {
            return
        }

        runCatching {
            val intent = Intent(this, SecondaryActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(secondary.displayId)
            startActivity(intent, options.toBundle())
        }
    }

    private fun findSecondaryDisplay(): Display? {
        val presentationDisplays = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        presentationDisplays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }?.let { return it }
        return displayManager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && it.state != Display.STATE_OFF }
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun openAllFilesPermissionSettings() {
        val intent = runCatching {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
        }.getOrElse {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        }
        runCatching { startActivity(intent) }
    }

    private fun openDefaultHomeSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun copyPickedFile(uri: Uri, targetPrefix: String): String? {
        return runCatching {
            val outDir = File(filesDir, "user_media").apply { mkdirs() }
            val outFile = File(outDir, "${targetPrefix}_${System.currentTimeMillis()}")
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            outFile.absolutePath
        }.getOrNull()
    }

    private fun resolveTreeUriToPath(uri: Uri): String? {
        val docId = uri.lastPathSegment ?: return null
        val parts = docId.split(":")
        if (parts.size < 2) return null
        val volume = parts[0]
        val relPath = parts[1]
        return if (volume.equals("primary", ignoreCase = true)) {
            "/storage/emulated/0/$relPath"
        } else {
            "/storage/$volume/$relPath"
        }
    }
}
