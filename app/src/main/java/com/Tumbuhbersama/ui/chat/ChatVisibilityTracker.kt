package com.Tumbuhbersama.ui.chat

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide tracker for whether the couple chat screen is currently visible in the foreground.
 * Updated by [ChatViewModel.onChatVisibilityChanged] so overlays in [com.Tumbuhbersama.MainActivity]
 * can suppress duplicate in-app banners while the user is actively viewing the chat.
 */
object ChatVisibilityTracker {
    private val _isChatVisible = MutableStateFlow(false)
    val isChatVisible: StateFlow<Boolean> = _isChatVisible.asStateFlow()

    private val _visibleRoomCode = MutableStateFlow<String?>(null)
    val visibleRoomCode: StateFlow<String?> = _visibleRoomCode.asStateFlow()

    fun setChatVisible(visible: Boolean, roomCode: String? = null) {
        _isChatVisible.value = visible
        _visibleRoomCode.value = if (visible) roomCode?.trim()?.uppercase() else null
    }

    fun reset() {
        setChatVisible(visible = false, roomCode = null)
    }
}
