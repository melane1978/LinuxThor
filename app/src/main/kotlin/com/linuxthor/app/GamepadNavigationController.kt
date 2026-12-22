package com.linuxthor.app

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.linuxthor.app.data.BottomPod
import com.linuxthor.app.data.GameLayoutMode
import com.linuxthor.app.state.ControlScreen
import com.linuxthor.app.state.ThorUiState
import com.linuxthor.app.state.ThorViewModel

/**
 * Shared physical gamepad and Back/B navigation handler used by both
 * [MainActivity] (top 6" display) and [SecondaryActivity] (bottom 3.92" display).
 *
 * Routes D-pad, joystick, and face buttons to whichever screen currently holds
 * [ThorUiState.activeControlScreen] so touching either display immediately transfers
 * control to that display.
 */
class GamepadNavigationController {

    private var lastAxisMoveMs: Long = 0L
    private var lastTriggerMoveMs: Long = 0L
    private var lastRightStickJumpMs: Long = 0L

    private fun isBottomControlActive(state: ThorUiState): Boolean {
        return state.activeControlScreen == ControlScreen.BOTTOM &&
            state.secondaryDisplayConnected &&
            !state.settings.singleScreenMode
    }

    private fun verticalStep(state: ThorUiState): Int {
        if (isBottomControlActive(state)) {
            return when (state.activePod) {
                BottomPod.HOME -> 4
                BottomPod.CONSOLES -> 3
                BottomPod.FAVORITES, BottomPod.RECENT, BottomPod.SEARCH, BottomPod.SETTINGS -> 1
            }
        }
        return when (state.activePod) {
            BottomPod.HOME, BottomPod.SETTINGS -> 1
            else -> if (state.settings.layoutMode == GameLayoutMode.GRID) 4 else 1
        }
    }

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

        // While a modal dialog is open, let Compose handle navigation inside the dialog
        if (state.gameMenuTarget != null ||
            state.deleteGameTarget != null ||
            state.corruptedRomTarget != null ||
            state.corruptedRescanTargets.isNotEmpty() ||
            state.missingBiosPrompt != null ||
            state.launchTroubleshootPrompt != null
        ) {
            return false
        }

        val isHandledButton = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2,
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

        val bottomActive = isBottomControlActive(state)
        val stepVert = verticalStep(state)

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> viewModel.moveSelection(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> viewModel.moveSelection(1)
            KeyEvent.KEYCODE_DPAD_UP -> viewModel.moveSelection(-stepVert)
            KeyEvent.KEYCODE_DPAD_DOWN -> viewModel.moveSelection(stepVert)
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                if (event.repeatCount == 0) {
                    if (bottomActive && state.activePod == BottomPod.SETTINGS) {
                        viewModel.cycleSettingsSubTab(-1)
                    } else {
                        viewModel.cyclePlatform(-1)
                    }
                }
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                if (event.repeatCount == 0) {
                    if (bottomActive && state.activePod == BottomPod.SETTINGS) {
                        viewModel.cycleSettingsSubTab(1)
                    } else {
                        viewModel.cyclePlatform(1)
                    }
                }
            }
            KeyEvent.KEYCODE_BUTTON_L2 -> if (event.repeatCount == 0) viewModel.cyclePod(-1)
            KeyEvent.KEYCODE_BUTTON_R2 -> if (event.repeatCount == 0) viewModel.cyclePod(1)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (event.repeatCount == 0) viewModel.launchSelected()
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (event.repeatCount == 0) {
                    if (bottomActive && state.activePod == BottomPod.HOME) {
                        viewModel.togglePinSelectedDesktopApp()
                    } else {
                        state.selectedGame?.let { viewModel.toggleFavorite(it) }
                    }
                }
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
                    if (nextPod == BottomPod.SETTINGS && state.secondaryDisplayConnected && !state.settings.singleScreenMode) {
                        viewModel.setControlScreen(ControlScreen.BOTTOM)
                    }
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
        if (state.gameMenuTarget != null || state.deleteGameTarget != null) return false

        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val now = SystemClock.uptimeMillis()

            // Analog L2/R2 triggers switch main bottom pods
            val lTrig = maxOf(
                event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_BRAKE)
            )
            val rTrig = maxOf(
                event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_GAS)
            )
            if (lTrig > 0.65f || rTrig > 0.65f) {
                if (now - lastTriggerMoveMs >= 260L) {
                    if (lTrig > rTrig) viewModel.cyclePod(-1) else viewModel.cyclePod(1)
                    lastTriggerMoveMs = now
                }
                return true
            }

            if (now - lastAxisMoveMs < 175L) return true

            val axisX = event.getAxisValue(MotionEvent.AXIS_X)
            val axisY = event.getAxisValue(MotionEvent.AXIS_Y)
            val stepVert = verticalStep(state)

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

            // Right stick horizontal: instant A-Z letter quick-jump when browsing games
            val browsingGames = !isBottomControlActive(state) &&
                state.activePod != BottomPod.HOME &&
                state.activePod != BottomPod.SETTINGS &&
                state.currentGames.size >= 2
            if (browsingGames && (now - lastRightStickJumpMs >= 220L)) {
                val rAxisZ = event.getAxisValue(MotionEvent.AXIS_Z)
                val rAxisRx = event.getAxisValue(MotionEvent.AXIS_RX)
                val rightX = if (kotlin.math.abs(rAxisZ) >= kotlin.math.abs(rAxisRx)) rAxisZ else rAxisRx
                when {
                    rightX < -0.65f -> {
                        viewModel.jumpToAdjacentLetter(-1)
                        lastRightStickJumpMs = now
                        return true
                    }
                    rightX > 0.65f -> {
                        viewModel.jumpToAdjacentLetter(1)
                        lastRightStickJumpMs = now
                        return true
                    }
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
            state.corruptedRescanTargets.isNotEmpty() -> viewModel.dismissCorruptedRescanPrompt()
            state.missingBiosPrompt != null -> viewModel.dismissMissingBiosPrompt()
            state.launchTroubleshootPrompt != null -> viewModel.dismissLaunchTroubleshootPrompt()
            state.corruptedRomTarget != null -> viewModel.dismissCorruptedRomPrompt()
            state.deleteGameTarget != null -> viewModel.dismissDeleteGamePrompt()
            state.gameMenuTarget != null -> viewModel.openGameMenu(null)
            state.activePod == BottomPod.SEARCH && state.searchQuery.isNotEmpty() -> {
                viewModel.updateSearchQuery("")
            }
            !isBottomControlActive(state) &&
                state.secondaryDisplayConnected &&
                !state.settings.singleScreenMode &&
                state.activePod == BottomPod.CONSOLES -> {
                // Return gamepad focus to the bottom Consoles grid first before exiting to Home
                viewModel.setControlScreen(ControlScreen.BOTTOM)
            }
            state.activePod != BottomPod.HOME -> viewModel.selectPod(BottomPod.HOME)
            else -> {
                // Already on Desktop Home – stay in launcher instead of exiting
            }
        }
    }
}
