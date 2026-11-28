package com.Tumbuhbersama.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.ui.auth.AuthAccountSnapshot
import com.Tumbuhbersama.ui.auth.observeAuthAccountFlow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val account: AuthAccountSnapshot = AuthAccountSnapshot(),
    val nickname: String = "",
    val roomCode: String = "",
    val bestStreak: Long = 0L,
    val daysTogether: Long = 0L,
    val isLinking: Boolean = false,
    val statusMessage: String? = null,
)

class ProfileViewModel(
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val auth: FirebaseAuth = Firebase.auth,
) : ViewModel() {

    private val _isLinking = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _manualRefreshTick = MutableStateFlow(0)

    private val authStateFlow = observeAuthAccountFlow(auth)

    private val prefsFlow = combine(
        preferencesRepository.nicknameFlow(currentUserId),
        preferencesRepository.roomCodeFlow(currentUserId),
        preferencesRepository.cachedBestStreakFlow(currentUserId),
        preferencesRepository.cachedDaysTogetherFlow(currentUserId),
    ) { nickname, roomCode, bestStreak, daysTogether ->
        ProfilePrefsSnapshot(nickname, roomCode, bestStreak, daysTogether)
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        authStateFlow,
        prefsFlow,
        _isLinking,
        _statusMessage,
        _manualRefreshTick,
    ) { account, prefs, linking, message, _ ->
        ProfileUiState(
            account = account,
            nickname = prefs.nickname,
            roomCode = prefs.roomCode,
            bestStreak = prefs.bestStreak,
            daysTogether = prefs.daysTogether,
            isLinking = linking,
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ProfileUiState(),
    )

    fun setLinking(linking: Boolean) {
        _isLinking.value = linking
    }

    fun onLinkSucceeded() {
        viewModelScope.launch {
            val roomCode = preferencesRepository.getRoomCodeOnce(currentUserId)
            val message = if (roomCode.isNotBlank()) {
                val verification = roomRepository.verifyRoomPreservedAfterUpgrade(roomCode)
                val preservedRoom = verification.getOrNull()
                if (preservedRoom != null) {
                    "Akun Google berhasil ditautkan! Ruang ${preservedRoom.roomCode} (${preservedRoom.totalExp} EXP) tetap aman 🌱"
                } else {
                    "Akun Google berhasil ditautkan! Data kalian tersimpan lintas perangkat 🌱"
                }
            } else {
                "Akun Google berhasil ditautkan! Data kalian tersimpan lintas perangkat 🌱"
            }
            _isLinking.value = false
            _manualRefreshTick.value += 1
            _statusMessage.value = message
        }
    }

    fun onLinkFailed(message: String) {
        _isLinking.value = false
        _statusMessage.value = message
    }

    fun onLinkCancelled() {
        _isLinking.value = false
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private data class ProfilePrefsSnapshot(
        val nickname: String,
        val roomCode: String,
        val bestStreak: Long,
        val daysTogether: Long,
    )
}
