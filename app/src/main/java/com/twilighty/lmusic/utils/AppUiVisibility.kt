package com.twilighty.lmusic.utils

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * Whether any LMusic screen is started (the process lifecycle, fed by `LMusicApplication`).
 * Work that only feeds the UI, such as the playback position ticker, waits on this instead of
 * running while the screen is off or another app is in front.
 *
 * Starts as visible, so code that runs before the first lifecycle event (and JVM tests) behaves
 * as it did before this existed.
 */
object AppUiVisibility {
    private val _isVisible = MutableStateFlow(true)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    fun setVisible(visible: Boolean) {
        _isVisible.value = visible
    }

    /** Returns at once when a screen is visible, otherwise suspends until one is. */
    suspend fun awaitVisible() {
        _isVisible.first { it }
    }
}
