package com.linuxthor.app

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.linuxthor.app.data.BottomPod
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.SecondaryDisplayPresentation
import com.linuxthor.app.ui.TopScreen
import com.linuxthor.app.ui.theme.LinuxThorTheme
import java.io.File

/**
 * Main launcher activity running on the AYN Thor's primary 6" display,
 * managing physical gamepad input and the secondary 3.92" touch Presentation.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: ThorViewModel by viewModels()
    private lateinit var displayManager: DisplayManager
    private var secondaryPresentation: SecondaryDisplayPresentation? = null
    private var lastAxisMoveMs: Long = 0L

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
                handleBackNavigation()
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
        viewModel.onPauseActivity()
        dismissSecondaryDisplay()
    }

    override fun onDestroy() {
        displayManager.unregisterDisplayListener(displayListener)
        dismissSecondaryDisplay()
        super.onDestroy()
    }

    /**
     * Intercepts physical gamepad & Back/B events at the dispatch level so they work
     * consistently across all menus, dialogs, and both top/bottom displays.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handleGamepadKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && handleGamepadMotionEvent(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    /**
     * Unified physical gamepad navigation (D-pad, ABXY, L1/R1, Start/Select, B/Back)
     * shared by both the top screen (MainActivity) and bottom screen (SecondaryDisplayPresentation).
     */
    private fun handleGamepadKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val state = viewModel.uiState.value

        // Always intercept B / Back consistently across every screen and dialog
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                handleBackNavigation()
            }
            return true
        }

        // While the per-game options dialog is open, only intercept B/Back here and let
        // Compose handle navigation inside the dialog itself
        if (state.gameMenuTarget != null) {
            return false
        }

        // When typing in Search, let hardware keyboard keys (except D-pad/gamepad buttons) pass through
        val isHandledButton = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_DPAD_CENTER -> true
            KeyEvent.KEYCODE_ENTER -> state.activePod != BottomPod.SEARCH
            else -> false
        }
        if (!isHandledButton) return false

        // Consume ACTION_UP too so Android never triggers default focus/dialog side effects
        if (event.action != KeyEvent.ACTION_DOWN) return true

        val stepVert = if (state.settings.layoutMode == GameLayoutMode.GRID || state.activePod == BottomPod.HOME) 4 else 1

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> viewModel.moveSelection(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> viewModel.moveSelection(1)
            KeyEvent.KEYCODE_DPAD_UP -> viewModel.moveSelection(-stepVert)
            KeyEvent.KEYCODE_DPAD_DOWN -> viewModel.moveSelection(stepVert)
            KeyEvent.KEYCODE_BUTTON_L1 -> if (event.repeatCount == 0) viewModel.cyclePlatform(-1)
            KeyEvent.KEYCODE_BUTTON_R1 -> if (event.repeatCount == 0) viewModel.cyclePlatform(1)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (event.repeatCount == 0) viewModel.launchSelected()
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (event.repeatCount == 0) state.selectedGame?.let { viewModel.toggleFavorite(it) }
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (event.repeatCount == 0) {
                    val nextPod = if (state.activePod == BottomPod.HOME) BottomPod.CONSOLES else BottomPod.HOME
                    viewModel.selectPod(nextPod)
                }
            }
            KeyEvent.KEYCODE_BUTTON_START -> {
                if (event.repeatCount == 0 && state.activePod != BottomPod.HOME && state.activePod != BottomPod.SETTINGS) {
                    state.selectedGame?.let { viewModel.openGameMenu(it) }
                }
            }
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (event.repeatCount == 0) {
                    val nextPod = if (state.activePod == BottomPod.SETTINGS) BottomPod.HOME else BottomPod.SETTINGS
                    viewModel.selectPod(nextPod)
                }
            }
        }
        return true
    }

    /**
     * Left analog stick navigation with smooth repeat throttling, shared across both displays.
     */
    private fun handleGamepadMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val now = SystemClock.uptimeMillis()
            if (now - lastAxisMoveMs < 175L) return true

            val axisX = event.getAxisValue(MotionEvent.AXIS_X)
            val axisY = event.getAxisValue(MotionEvent.AXIS_Y)
            val state = viewModel.uiState.value
            val stepVert = if (state.settings.layoutMode == GameLayoutMode.GRID || state.activePod == BottomPod.HOME) 4 else 1

            when {
                axisX < -0.55f -> {
                    viewModel.moveSelection(-1)
                    lastAxisMoveMs = now
                    return true
                }
                axisX > 0.55f -> {
                    viewModel.moveSelection(1)
                    lastAxisMoveMs = now
                    return true
                }
                axisY < -0.55f -> {
                    viewModel.moveSelection(-stepVert)
                    lastAxisMoveMs = now
                    return true
                }
                axisY > 0.55f -> {
                    viewModel.moveSelection(stepVert)
                    lastAxisMoveMs = now
                    return true
                }
            }
        }
        return false
    }

    private fun handleBackNavigation() {
        val state = viewModel.uiState.value
        when {
            state.gameMenuTarget != null -> viewModel.openGameMenu(null)
            state.activePod == BottomPod.SEARCH && state.searchQuery.isNotEmpty() -> {
                viewModel.updateSearchQuery("")
            }
            state.activePod != BottomPod.HOME -> viewModel.selectPod(BottomPod.HOME)
            else -> {
                // Already on Desktop Home – stay in launcher instead of exiting
            }
        }
    }

    private fun syncSecondaryDisplay() {
        val secondary = findSecondaryDisplay()
        viewModel.setSecondaryDisplayConnected(secondary != null)

        val singleScreen = viewModel.uiState.value.settings.singleScreenMode
        if (secondary == null || singleScreen) {
            dismissSecondaryDisplay()
            return
        }

        if (secondaryPresentation?.display?.displayId == secondary.displayId && secondaryPresentation?.isShowing == true) {
            return
        }

        dismissSecondaryDisplay()
        runCatching {
            val pres = SecondaryDisplayPresentation(
                outerContext = this,
                display = secondary,
                viewModel = viewModel,
                onPickWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                onPickBgm = { bgmPicker.launch(arrayOf("audio/*")) },
                onPickRomFolder = { romFolderPicker.launch(null) },
                onOpenHomeSettings = ::openDefaultHomeSettings,
                onGamepadKeyEvent = ::handleGamepadKeyEvent,
                onGamepadMotionEvent = ::handleGamepadMotionEvent,
                onBackAction = ::handleBackNavigation
            )
            pres.show()
            secondaryPresentation = pres
        }
    }

    private fun findSecondaryDisplay(): Display? {
        val presentationDisplays = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        presentationDisplays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }?.let { return it }
        return displayManager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && it.state != Display.STATE_OFF }
    }

    private fun dismissSecondaryDisplay() {
        runCatching { secondaryPresentation?.dismiss() }
        secondaryPresentation = null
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
