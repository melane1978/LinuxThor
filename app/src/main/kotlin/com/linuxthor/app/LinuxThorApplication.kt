package com.linuxthor.app

import android.app.Application
import com.linuxthor.app.state.ThorViewModel

/**
 * Application class holding a single shared [ThorViewModel] instance so both
 * the primary 6" top display ([MainActivity]) and the standalone secondary 3.92"
 * bottom display ([SecondaryActivity]) remain synchronized in real time.
 */
class LinuxThorApplication : Application() {
    private val viewModelLazy = lazy { ThorViewModel(this) }
    val sharedViewModel: ThorViewModel
        get() = viewModelLazy.value

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (viewModelLazy.isInitialized()) {
            sharedViewModel.onTrimMemory(level)
        }
    }
}
