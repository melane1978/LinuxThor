package com.linuxthor.app

import android.app.ActivityOptions
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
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
import com.linuxthor.app.data.LibretroCoreRepository
import com.linuxthor.app.player.BuiltInRetroActivity
import com.linuxthor.app.state.ControlScreen
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.BottomScreen
import com.linuxthor.app.ui.NowPlayingScreen
import com.linuxthor.app.ui.theme.LinuxThorTheme
import java.io.File
import java.lang.ref.WeakReference

/**
 * Standalone secondary-display Activity registered as Android's SECONDARY_HOME
 * for the AYN Thor's bottom 3.92" AMOLED display.
 *
 * Because this runs in its own task on the secondary display, launching a single-screen
 * game or app on the top 6" display never dismisses LinuxThor's bottom screen or falls
 * back to the stock AYN launcher; instead, it transitions smoothly into [NowPlayingScreen].
 */
class SecondaryActivity : ComponentActivity() {

    private val viewModel: ThorViewModel
        get() = (application as LinuxThorApplication).sharedViewModel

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        registerActiveInstance(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                gamepadController.handleBackNavigation(viewModel, isSecondaryDisplay = true)
            }
        })

        setContent {
            val state by viewModel.uiState.collectAsState()

            LaunchedEffect(state.settings.singleScreenMode) {
                if (state.settings.singleScreenMode) {
                    finish()
                }
            }

            // Dim bottom AMOLED panel brightness when OLED Sleep is active
            LaunchedEffect(state.oledBlackout) {
                applyOledBrightness(state.oledBlackout)
            }

            LinuxThorTheme(
                preset = state.settings.themePreset,
                surfaceStyle = state.settings.surfaceStyle
            ) {
                if (state.shouldShowNowPlaying) {
                    NowPlayingScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenApps = { viewModel.openBottomAppsDuringGame() },
                        onOpenMenu = { viewModel.setShowBottomMenuDuringGame(true) },
                        onToggleOledBlackout = { viewModel.setOledBlackout(it) },
                        onToggleGameMenu = {
                            if (!BuiltInRetroActivity.toggleGameMenu()) {
                                LibretroCoreRepository.sendCorePackCommand(this, LibretroCoreRepository.CMD_MENU)
                            }
                        },
                        onQuickSave = {
                            if (!BuiltInRetroActivity.triggerQuickSave()) {
                                LibretroCoreRepository.sendCorePackCommand(this, LibretroCoreRepository.CMD_QUICK_SAVE)
                            }
                        },
                        onQuickLoad = {
                            if (!BuiltInRetroActivity.triggerQuickLoad()) {
                                LibretroCoreRepository.sendCorePackCommand(this, LibretroCoreRepository.CMD_QUICK_LOAD)
                            }
                        },
                        onCloseGame = ::closeRunningGame,
                        onReturnHome = ::bringTopLauncherToFront
                    )
                } else {
                    BottomScreen(
                        state = state,
                        viewModel = viewModel,
                        onPickWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                        onPickBgm = { bgmPicker.launch(arrayOf("audio/*")) },
                        onPickRomFolder = { romFolderPicker.launch(null) },
                        onOpenHomeSettings = ::openDefaultHomeSettings,
                        embeddedInTopScreen = false
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        registerActiveInstance(this)
        resumedDisplayId = display?.displayId
    }

    override fun onPause() {
        if (resumedDisplayId == display?.displayId) {
            resumedDisplayId = null
        }
        super.onPause()
    }

    override fun onDestroy() {
        applyOledBrightness(false)
        clearActiveInstance(this)
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (gamepadController.handleKeyEvent(event, viewModel, isSecondaryDisplay = true)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.actionMasked == MotionEvent.ACTION_DOWN) {
            viewModel.setControlScreen(ControlScreen.BOTTOM)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && gamepadController.handleMotionEvent(event, viewModel, isSecondaryDisplay = true)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun applyOledBrightness(blackout: Boolean) {
        val attrs = window.attributes
        val target = if (blackout) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (attrs.screenBrightness != target) {
            attrs.screenBrightness = target
            window.attributes = attrs
        }
    }

    private fun bringTopLauncherToFront() {
        viewModel.setOledBlackout(false)
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
        runCatching { startActivity(intent, options.toBundle()) }
            .onFailure { runCatching { startActivity(intent) } }
    }

    /** Closes the active built-in or Core Pack game (saving SRAM) or returns the top screen to LinuxThor. */
    private fun closeRunningGame() {
        val closedBuiltIn = BuiltInRetroActivity.closeActiveGame()
        if (!closedBuiltIn) {
            LibretroCoreRepository.sendCorePackCommand(this, LibretroCoreRepository.CMD_CLOSE)
        }
        viewModel.clearActiveSession()
        if (!closedBuiltIn) {
            bringTopLauncherToFront()
        }
    }

    private fun openDefaultHomeSettings() {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
        runCatching { startActivity(intent, options.toBundle()) }
            .onFailure { runCatching { startActivity(intent) } }
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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

    companion object {
        @Volatile
        private var activeRef: WeakReference<SecondaryActivity>? = null

        @Volatile
        private var resumedDisplayId: Int? = null

        private fun registerActiveInstance(activity: SecondaryActivity) {
            activeRef = WeakReference(activity)
        }

        private fun clearActiveInstance(activity: SecondaryActivity) {
            if (activeRef?.get() === activity) {
                activeRef = null
                resumedDisplayId = null
            }
        }

        fun currentDisplayId(): Int? {
            val instance = activeRef?.get()
            if (instance != null && !instance.isFinishing && !instance.isDestroyed) {
                instance.display?.displayId?.let { return it }
            }
            return resumedDisplayId
        }

        fun isResumedOnDisplay(displayId: Int): Boolean {
            val instance = activeRef?.get() ?: return false
            if (instance.isFinishing || instance.isDestroyed) return false
            return resumedDisplayId == displayId && instance.display?.displayId == displayId
        }

        fun finishIfRunning() {
            activeRef?.get()?.let { act ->
                if (!act.isFinishing && !act.isDestroyed) {
                    act.finish()
                }
            }
        }
    }
}
