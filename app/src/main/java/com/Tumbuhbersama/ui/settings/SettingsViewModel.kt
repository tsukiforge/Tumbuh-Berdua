package com.Tumbuhbersama.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.audio.MorningAmbientAudioEngine
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.notifications.ReminderScheduler
import com.Tumbuhbersama.notifications.ReminderSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val roomCode: String = "",
    val nickname: String = "",
    val enabledSlotIds: Set<String> = setOf(ReminderSlot.MORNING_MAIN.id),
    val ambientSoundEnabled: Boolean = true,
    val ambientWeather: AmbientWeather = AmbientWeather.AUTO,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
)

class SettingsViewModel(
    private val roomRepository: RoomRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val ambientAudioEngine: MorningAmbientAudioEngine,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val prefsFlow = combine(
        preferencesRepository.roomCodeFlow,
        preferencesRepository.nicknameFlow,
        preferencesRepository.enabledReminderIdsFlow,
        preferencesRepository.ambientSoundEnabledFlow,
        preferencesRepository.ambientWeatherFlow,
    ) { roomCode, nickname, enabledIds, ambientEnabled, ambientWeather ->
        SettingsPrefsSnapshot(roomCode, nickname, enabledIds, ambientEnabled, ambientWeather)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsFlow,
        _isBusy,
        _statusMessage,
    ) { prefs, busy, status ->
        SettingsUiState(
            roomCode = prefs.roomCode,
            nickname = prefs.nickname,
            enabledSlotIds = prefs.enabledIds,
            ambientSoundEnabled = prefs.ambientEnabled,
            ambientWeather = prefs.ambientWeather,
            isBusy = busy,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState(),
    )

    fun toggleAmbientSound(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAmbientSoundEnabled(enabled)
            if (enabled) {
                ambientAudioEngine.playTreeInteraction(
                    stage = TreeStage.YOUNG_TREE,
                    isMorning = TreeConfig.isMorningAmbientTime(),
                    weather = uiState.value.ambientWeather,
                )
                _statusMessage.value = "Suara suasana diaktifkan 🍃"
            } else {
                ambientAudioEngine.releaseAll()
                _statusMessage.value = "Suara suasana dimatikan 🔇"
            }
        }
    }

    fun selectAmbientWeather(weather: AmbientWeather) {
        viewModelScope.launch {
            preferencesRepository.setAmbientWeather(weather)
            if (uiState.value.ambientSoundEnabled) {
                ambientAudioEngine.playWeatherTransition(
                    weather = weather,
                    stage = TreeStage.YOUNG_TREE,
                    isMorning = TreeConfig.isMorningAmbientTime(),
                )
            }
            _statusMessage.value = "Cuaca suasana: ${weather.label}"
        }
    }

    fun previewMorningAmbience() {
        ambientAudioEngine.playWeatherTransition(
            weather = uiState.value.ambientWeather,
            stage = TreeStage.TALL_TREE,
            isMorning = true,
        )
    }

    fun toggleReminder(slot: ReminderSlot, enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReminderSlotEnabled(slot, enabled)
            if (enabled) {
                reminderScheduler.scheduleSlot(slot, forceNextDay = false)
                _statusMessage.value = "Pengingat ${slot.displayTime} diaktifkan 🔔"
            } else {
                reminderScheduler.cancelSlot(slot)
                _statusMessage.value = "Pengingat ${slot.displayTime} dimatikan"
            }
        }
    }

    fun updateNickname(newNickname: String) {
        val clean = newNickname.trim().take(24)
        if (clean.isEmpty()) {
            _statusMessage.value = "Nama panggilan tidak boleh kosong."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            preferencesRepository.saveNickname(clean)
            val code = preferencesRepository.getRoomCodeOnce()
            if (code.isNotBlank()) {
                val res = roomRepository.updateNickname(code, clean)
                _statusMessage.value = if (res.isSuccess) {
                    "Nama panggilan diperbarui 🌱"
                } else {
                    res.exceptionOrNull()?.localizedMessage ?: "Gagal memperbarui nama di ruangan."
                }
            } else {
                _statusMessage.value = "Nama panggilan disimpan 🌱"
            }
            _isBusy.value = false
        }
    }

    fun leaveRoom(onLeft: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val code = preferencesRepository.getRoomCodeOnce()
            if (code.isNotBlank()) {
                roomRepository.leaveRoom(code)
            }
            preferencesRepository.clearRoomCode()
            _isBusy.value = false
            onLeft()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private data class SettingsPrefsSnapshot(
        val roomCode: String,
        val nickname: String,
        val enabledIds: Set<String>,
        val ambientEnabled: Boolean,
        val ambientWeather: AmbientWeather,
    )
}
