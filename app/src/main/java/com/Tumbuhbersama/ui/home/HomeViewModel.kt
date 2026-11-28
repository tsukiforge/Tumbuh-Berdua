package com.Tumbuhbersama.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.config.StreakMilestone
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val savedNickname: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val cachedBestStreak: Long = 0L,
    val cachedDaysTogether: Long = 0L,
) {
    val unlockedMilestone: StreakMilestone?
        get() = TreeConfig.highestMilestoneForStreak(cachedBestStreak)
}

class HomeViewModel(
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        preferencesRepository.nicknameFlow(currentUserId),
        preferencesRepository.cachedBestStreakFlow(currentUserId),
        preferencesRepository.cachedDaysTogetherFlow(currentUserId),
        _isLoading,
        _errorMessage,
    ) { nickname, bestStreak, daysTogether, loading, error ->
        HomeUiState(
            savedNickname = nickname,
            isLoading = loading,
            errorMessage = error,
            cachedBestStreak = bestStreak,
            cachedDaysTogether = daysTogether,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = HomeUiState(),
    )

    fun clearError() {
        _errorMessage.update { null }
    }

    fun createRoom(nicknameInput: String, onJoined: (String) -> Unit) {
        val nick = nicknameInput.trim().take(24)
        if (nick.isEmpty()) {
            _errorMessage.value = "Masukkan nama panggilanmu dulu ya 🌱"
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            preferencesRepository.saveNickname(currentUserId, nick)
            val result = roomRepository.createRoom(nick)
            _isLoading.value = false
            result
                .onSuccess { code ->
                    preferencesRepository.saveRoomCode(currentUserId, code)
                    onJoined(code)
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Gagal membuat ruangan."
                }
        }
    }

    fun joinRoom(roomCodeInput: String, nicknameInput: String, onJoined: (String) -> Unit) {
        val nick = nicknameInput.trim().take(24)
        val code = roomCodeInput.trim().uppercase()
        if (nick.isEmpty()) {
            _errorMessage.value = "Masukkan nama panggilanmu dulu ya 🌱"
            return
        }
        if (code.length != TreeConfig.ROOM_CODE_LENGTH) {
            _errorMessage.value = "Kode ruangan harus 6 karakter."
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            preferencesRepository.saveNickname(currentUserId, nick)
            val result = roomRepository.joinRoom(code, nick)
            _isLoading.value = false
            result
                .onSuccess { joinedCode ->
                    preferencesRepository.saveRoomCode(currentUserId, joinedCode)
                    onJoined(joinedCode)
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Gagal bergabung ke ruangan."
                }
        }
    }
}
