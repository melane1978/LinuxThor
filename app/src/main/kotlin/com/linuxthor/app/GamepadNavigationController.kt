package com.linuxthor.app

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.linuxthor.app.data.BottomPod
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.state.ThorViewModel

/**
 * Shared physical gamepad and Back/B navigation handler used by both
 * [MainActivity] (top 6" display) and [SecondaryActivity] (bottom 3.92" display)
 * so hardware controls behave identically regardless of which display holds focus.
 */
class GamepadNavigationController {

    private var lastAxisMoveMs: Long = 0L

    fun handleKeyEvent(
        event: KeyEvent,
        viewModel: ThorViewModel,
        isSecondaryDisplay: Boolean = false
    ): Boolean {
        val keyCode = event.keyCode
        val state = viewModel.uiState.value

        // On the secondary display while a game/app runs on top, only intercept B/Back to return to Now Playing
        if (isSecondaryDisplay && !state.topScreenResumed) {
            if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    handleBackNavigation(viewModel, isSecondaryDisplay = true)
                }
                return true
            }
            return false
        }

        // Always intercept B / Back consistently across every screen and dialog
        if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                handleBackNavigation(viewModel, isSecondaryDisplay = isSecondaryDisplay)
            }
            return true
        }

        // While the per-game options dialog is open, let Compose handle navigation inside the dialog
        if (state.gameMenuTarget != null) {
            return false
        }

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

    fun handleMotionEvent(
        event: MotionEvent,
        viewModel: ThorViewModel,
        isSecondaryDisplay: Boolean = false
    ): Boolean {
        val state = viewModel.uiState.value
        if (isSecondaryDisplay && !state.topScreenResumed) return false

        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val now = SystemClock.uptimeMillis()
            if (now - lastAxisMoveMs < 175L) return true

            val axisX = event.getAxisValue(MotionEvent.AXIS_X)
            val axisY = event.getAxisValue(MotionEvent.AXIS_Y)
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

    fun handleBackNavigation(viewModel: ThorViewModel, isSecondaryDisplay: Boolean = false) {
        val state = viewModel.uiState.value
        if (isSecondaryDisplay && !state.topScreenResumed) {
            if (state.oledBlackout) {
                viewModel.setOledBlackout(false)
            } else if (state.showBottomMenuDuringGame) {
                viewModel.setShowBottomMenuDuringGame(false)
            }
            return
        }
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
}
