package com.linuxthor.app.ui

import android.app.Presentation
import android.content.Context
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.linuxthor.app.state.ThorViewModel
import com.linuxthor.app.ui.theme.LinuxThorTheme

/**
 * Renders the Cocoon-style Pods UI on the AYN Thor's secondary 3.92" AMOLED touch display.
 * Forwards all hardware gamepad & Back/B events to the unified MainActivity handler so both
 * screens always stay synchronized regardless of which display currently holds focus.
 */
class SecondaryDisplayPresentation(
    outerContext: Context,
    display: Display,
    private val viewModel: ThorViewModel,
    private val onPickWallpaper: () -> Unit,
    private val onPickBgm: () -> Unit,
    private val onPickRomFolder: () -> Unit,
    private val onOpenHomeSettings: () -> Unit,
    private val onGamepadKeyEvent: (KeyEvent) -> Boolean,
    private val onGamepadMotionEvent: (MotionEvent) -> Boolean,
    private val onBackAction: () -> Unit
) : Presentation(outerContext, display),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedStateRegistryController.performRestore(savedInstanceState)

        // Never let B / Back dismiss the bottom display window
        setCancelable(false)
        setCanceledOnTouchOutside(false)

        @Suppress("DEPRECATION")
        window?.apply {
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@SecondaryDisplayPresentation)
            setViewTreeViewModelStoreOwner(this@SecondaryDisplayPresentation)
            setViewTreeSavedStateRegistryOwner(this@SecondaryDisplayPresentation)
            setContent {
                val state by viewModel.uiState.collectAsState()
                LinuxThorTheme(
                    preset = state.settings.themePreset,
                    surfaceStyle = state.settings.surfaceStyle
                ) {
                    BottomScreen(
                        state = state,
                        viewModel = viewModel,
                        onPickWallpaper = onPickWallpaper,
                        onPickBgm = onPickBgm,
                        onPickRomFolder = onPickRomFolder,
                        onOpenHomeSettings = onOpenHomeSettings,
                        embeddedInTopScreen = false
                    )
                }
            }
        }

        setContentView(composeView)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (onGamepadKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (onGamepadMotionEvent(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        onBackAction()
    }

    override fun onStart() {
        super.onStart()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onStop() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onStop()
    }

    override fun dismiss() {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        viewModelStore.clear()
        super.dismiss()
    }
}
