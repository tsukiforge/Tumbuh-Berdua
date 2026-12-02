package com.Tumbuhbersama.notifications

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks whether the application process is currently in the foreground (STARTED or RESUMED)
 * using [ProcessLifecycleOwner].
 */
object AppForegroundTracker : DefaultLifecycleObserver {
    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    @Volatile
    private var started = false

    fun start(lifecycleOwner: LifecycleOwner = ProcessLifecycleOwner.get()) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            runCatching {
                val lifecycle = lifecycleOwner.lifecycle
                _isForeground.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                lifecycle.addObserver(this)
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        _isForeground.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        _isForeground.value = false
    }
}
