package com.Tumbuhbersama.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.audio.MorningAmbientAudioEngine
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.notifications.ChatNotificationManager
import com.Tumbuhbersama.notifications.NotificationDiagnosticsSnapshot
import com.Tumbuhbersama.notifications.NotificationDispatcher
import com.Tumbuhbersama.notifications.ReminderScheduler
import com.Tumbuhbersama.notifications.ReminderSlot
import com.Tumbuhbersama.notifications.collectNotificationDiagnostics
import com.Tumbuhbersama.ui.chat.ChatVisibilityTracker
import com.Tumbuhbersama.widget.WidgetRefreshScheduler
import java.lang.ref.WeakReference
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
    val isDeletingAccount: Boolean = false,
    val statusMessage: String? = null,
    val diagnostics: NotificationDiagnosticsSnapshot = NotificationDiagnosticsSnapshot(),
)

class SettingsViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val ambientAudioEngine: MorningAmbientAudioEngine,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _isDeletingAccount = MutableStateFlow(false)
    private val _diagnosticsRefreshTick = MutableStateFlow(0)
    private var uiContextRef: WeakReference<Context> = WeakReference(appContext)

    private val prefsFlow = combine(
        preferencesRepository.roomCodeFlow(currentUserId),
        preferencesRepository.nicknameFlow(currentUserId),
        preferencesRepository.enabledReminderIdsFlow,
        preferencesRepository.ambientSoundEnabledFlow,
        preferencesRepository.ambientWeatherFlow,
    ) { roomCode, nickname, enabledIds, ambientEnabled, ambientWeather ->
        SettingsPrefsSnapshot(roomCode, nickname, enabledIds, ambientEnabled, ambientWeather)
    }

    private val diagnosticsFlow = combine(
        preferencesRepository.notifPermissionAskedFlow,
        preferencesRepository.lastReminderWorkerRunFlow,
        preferencesRepository.enabledReminderIdsFlow,
        _diagnosticsRefreshTick,
    ) { hasAskedPermission, lastWorkerRun, enabledIds, _ ->
        val enabledSlots = ReminderSlot.entries.filter { it.id in enabledIds }.toSet()
        val effectiveContext = uiContextRef.get() ?: appContext
        collectNotificationDiagnostics(
            context = effectiveContext,
            hasAskedPermission = hasAskedPermission,
            enabledSlots = enabledSlots,
            lastWorkerRunAtMillis = lastWorkerRun.first,
            lastWorkerDecision = lastWorkerRun.second,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsFlow,
        _isBusy,
        _isDeletingAccount,
        _statusMessage,
        diagnosticsFlow,
    ) { prefs, busy, deleting, status, diagnostics ->
        SettingsUiState(
            roomCode = prefs.roomCode,
            nickname = prefs.nickname,
            enabledSlotIds = prefs.enabledIds,
            ambientSoundEnabled = prefs.ambientEnabled,
            ambientWeather = prefs.ambientWeather,
            isBusy = busy,
            isDeletingAccount = deleting,
            statusMessage = status,
            diagnostics = diagnostics,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState(),
    )

    fun refreshDiagnostics(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        _diagnosticsRefreshTick.value += 1
    }

    fun markNotificationPermissionAsked(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            preferencesRepository.setNotifPermissionAsked(true)
            _diagnosticsRefreshTick.value += 1
        }
    }

    fun sendTestNotifications(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        val sent = NotificationDispatcher.sendTestNotifications(appContext)
        _statusMessage.value = if (sent) {
            "2 notifikasi tes dikirim! Periksa panel notifikasimu."
        } else {
            "Izin notifikasi belum aktif — aktifkan dulu agar tes bisa tampil."
        }
        _diagnosticsRefreshTick.value += 1
    }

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
            preferencesRepository.saveNickname(currentUserId, clean)
            val code = preferencesRepository.getRoomCodeOnce(currentUserId)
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
            val code = preferencesRepository.getRoomCodeOnce(currentUserId)
            if (code.isNotBlank()) {
                roomRepository.leaveRoom(code)
            }
            preferencesRepository.clearRoomCode(currentUserId)
            _isBusy.value = false
            onLeft()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun reportStatus(message: String) {
        _statusMessage.value = message
    }

    /**
     * Deletes the room data owned by this account and clears the local session. The Firebase
     * account itself is removed afterwards by the sign-in helper, once reauthentication succeeds.
     */
    suspend fun purgeAccountData(): Result<Unit> {
        _isDeletingAccount.value = true
        return try {
            val code = preferencesRepository.getRoomCodeOnce(currentUserId)
            val result = roomRepository.deleteAccountData(knownRoomCode = code)
            if (result.isSuccess) {
                ReminderSlot.entries.forEach { reminderScheduler.cancelSlot(it) }
                WidgetRefreshScheduler.cancel(appContext)
                ambientAudioEngine.releaseAll()
                clearAccountNotificationArtifacts(appContext, code)
                preferencesRepository.clearUserData(currentUserId)
            }
            result
        } finally {
            _isDeletingAccount.value = false
        }
    }

    internal companion object {
        internal fun clearAccountNotificationArtifacts(context: Context, roomCode: String) {
            if (roomCode.isNotBlank()) {
                ChatNotificationManager.cancelChatNotification(context, roomCode)
                ChatNotificationManager.removeConversationShortcut(context, roomCode)
            }
            NotificationDispatcher.cancelTestNotifications(context)
            ChatVisibilityTracker.reset()
        }
    }

    private data class SettingsPrefsSnapshot(
        val roomCode: String,
        val nickname: String,
        val enabledIds: Set<String>,
        val ambientEnabled: Boolean,
        val ambientWeather: AmbientWeather,
    )
}
