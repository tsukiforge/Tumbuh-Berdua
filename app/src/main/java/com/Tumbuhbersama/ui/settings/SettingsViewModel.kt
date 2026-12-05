package com.Tumbuhbersama.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.audio.MorningAmbientAudioEngine
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.config.TreeStage
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingController
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.location.computeLocationPermissionState
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.hasConsentForCurrentPartner
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.resolveLocationSharingStatus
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
import kotlinx.coroutines.flow.flowOf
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
    val partnerUid: String = "",
    val locationSharingEnabled: Boolean = false,
    val locationSharingPaused: Boolean = false,
    val locationPrecision: LocationPrecision = LocationPrecision.EXACT,
    val locationConsentShown: Boolean = false,
    val locationConsentPartnerUid: String = "",
    val hasPartnerConsent: Boolean = false,
    val locationPermissionAsked: Boolean = false,
    val locationPermissionState: LocationPermissionState = LocationPermissionState.CanAsk,
    val locationServicesEnabled: Boolean = true,
    val locationSharingStatus: LocationSharingStatus = LocationSharingStatus.OFF,
    val locationOneTimeNotice: String? = null,
)

class SettingsViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val ambientAudioEngine: MorningAmbientAudioEngine,
    private val locationRepository: LocationRepository? = null,
    private val locationSharingController: LocationSharingController? = null,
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

    private val locationConsentAndPermissionFlow = combine(
        preferencesRepository.locationConsentShownFlow(currentUserId),
        preferencesRepository.locationConsentPartnerUidFlow(currentUserId),
        preferencesRepository.locationPermissionAskedFlow,
        locationSharingController?.partnerUidFlow ?: flowOf(""),
    ) { consentShown, consentPartnerUid, permissionAsked, partnerUid ->
        LocationConsentSnapshot(
            consentShown = consentShown,
            consentPartnerUid = consentPartnerUid,
            permissionAsked = permissionAsked,
            partnerUid = partnerUid,
        )
    }

    private val locationPrefsFlow = combine(
        preferencesRepository.locationSharingEnabledFlow(currentUserId),
        preferencesRepository.locationSharingPausedFlow(currentUserId),
        preferencesRepository.locationPrecisionFlow(currentUserId),
        locationConsentAndPermissionFlow,
    ) { enabled, paused, precision, consent ->
        LocationPrefsSnapshot(
            enabled = enabled,
            paused = paused,
            precision = precision,
            consentShown = consent.consentShown,
            consentPartnerUid = consent.consentPartnerUid,
            permissionAsked = consent.permissionAsked,
            partnerUid = consent.partnerUid,
        )
    }

    private val locationEnvironmentFlow = combine(
        locationPrefsFlow,
        _diagnosticsRefreshTick,
    ) { locPrefs, _ ->
        val effectiveContext = uiContextRef.get() ?: appContext
        val permissionState = computeLocationPermissionState(
            context = effectiveContext,
            hasAskedBefore = locPrefs.permissionAsked,
        )
        val hasPermission = hasAnyLocationPermission(effectiveContext)
        val servicesEnabled = isLocationServicesEnabled(effectiveContext)
        val hasPartner = locPrefs.partnerUid.isNotBlank()
        val hasPartnerConsent = hasConsentForCurrentPartner(
            consentShown = locPrefs.consentShown,
            consentedPartnerUid = locPrefs.consentPartnerUid,
            currentPartnerUid = locPrefs.partnerUid,
        )
        val status = resolveLocationSharingStatus(
            enabled = locPrefs.enabled,
            paused = locPrefs.paused,
            hasPermission = hasPermission,
            locationServicesEnabled = servicesEnabled,
            hasPartner = hasPartner,
            hasConsentForPartner = hasPartnerConsent,
        )
        LocationStateSnapshot(
            prefs = locPrefs,
            permissionState = permissionState,
            servicesEnabled = servicesEnabled,
            hasPartnerConsent = hasPartnerConsent,
            status = status,
        )
    }

    private val coreUiStateFlow = combine(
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
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        coreUiStateFlow,
        locationEnvironmentFlow,
        locationSharingController?.oneTimeNotice ?: flowOf(null),
    ) { base, loc, notice ->
        base.copy(
            partnerUid = loc.prefs.partnerUid,
            locationSharingEnabled = loc.prefs.enabled,
            locationSharingPaused = loc.prefs.paused,
            locationPrecision = loc.prefs.precision,
            locationConsentShown = loc.prefs.consentShown,
            locationConsentPartnerUid = loc.prefs.consentPartnerUid,
            hasPartnerConsent = loc.hasPartnerConsent,
            locationPermissionAsked = loc.prefs.permissionAsked,
            locationPermissionState = loc.permissionState,
            locationServicesEnabled = loc.servicesEnabled,
            locationSharingStatus = loc.status,
            locationOneTimeNotice = notice,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState(),
    )

    fun refreshDiagnostics(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        _diagnosticsRefreshTick.value += 1
        locationSharingController?.refreshEnvironmentState()
    }

    fun markNotificationPermissionAsked(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            preferencesRepository.setNotifPermissionAsked(true)
            _diagnosticsRefreshTick.value += 1
        }
    }

    fun markLocationConsentAgreed(
        uiContext: Context = appContext,
        partnerUid: String = uiState.value.partnerUid,
    ) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            preferencesRepository.setLocationConsentShown(currentUserId, true)
            if (partnerUid.isNotBlank()) {
                preferencesRepository.setLocationConsentPartnerUid(currentUserId, partnerUid)
            }
            _diagnosticsRefreshTick.value += 1
            locationSharingController?.refreshEnvironmentState()
        }
    }

    fun markLocationPermissionAsked(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            preferencesRepository.setLocationPermissionAsked(true)
            _diagnosticsRefreshTick.value += 1
            locationSharingController?.refreshEnvironmentState()
        }
    }

    fun enableLocationSharing(
        uiContext: Context = appContext,
        partnerUid: String = uiState.value.partnerUid,
    ) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            if (partnerUid.isBlank()) {
                _statusMessage.value = "Menunggu pasangan bergabung di ruangan sebelum membagikan lokasi."
                return@launch
            }
            preferencesRepository.setLocationConsentShown(currentUserId, true)
            preferencesRepository.setLocationConsentPartnerUid(currentUserId, partnerUid)
            preferencesRepository.setLocationSharingEnabled(currentUserId, true)
            preferencesRepository.setLocationSharingPaused(currentUserId, false)
            locationSharingController?.resetWriteCursor()
            _diagnosticsRefreshTick.value += 1
            locationSharingController?.refreshEnvironmentState()
            _statusMessage.value = if (isLocationServicesEnabled(uiContext)) {
                "Berbagi lokasi aktif saat aplikasi dibuka 📍"
            } else {
                "Berbagi lokasi diaktifkan, namun layanan lokasi perangkat sedang mati."
            }
        }
    }

    fun toggleLocationPause(uiContext: Context = appContext) {
        uiContextRef = WeakReference(uiContext)
        viewModelScope.launch {
            val current = uiState.value
            if (!current.locationSharingEnabled) return@launch
            val nextPaused = !current.locationSharingPaused
            if (nextPaused) {
                _isBusy.value = true
                preferencesRepository.setLocationSharingPaused(currentUserId, true)
                locationSharingController?.resetWriteCursor()
                locationSharingController?.refreshEnvironmentState()
                val code = preferencesRepository.getRoomCodeOnce(currentUserId)
                val deleteResult = if (code.isNotBlank() && locationRepository != null) {
                    locationRepository.stopSharing(code)
                } else {
                    Result.success(Unit)
                }
                _isBusy.value = false
                _diagnosticsRefreshTick.value += 1
                _statusMessage.value = if (deleteResult.isSuccess) {
                    "Berbagi lokasi dijeda & lokasimu disembunyikan dari pasangan"
                } else {
                    deleteResult.exceptionOrNull()?.localizedMessage
                        ?: "Berbagi lokasi dijeda, namun gagal menghapus lokasi di server."
                }
            } else {
                if (current.partnerUid.isBlank()) {
                    _statusMessage.value = "Menunggu pasangan bergabung di ruangan sebelum melanjutkan berbagi lokasi."
                    return@launch
                }
                if (!hasConsentForCurrentPartner(
                        consentShown = current.locationConsentShown,
                        consentedPartnerUid = current.locationConsentPartnerUid,
                        currentPartnerUid = current.partnerUid,
                    )
                ) {
                    _statusMessage.value = "Persetujuan ulang diperlukan sebelum melanjutkan berbagi lokasi."
                    return@launch
                }
                locationSharingController?.resetWriteCursor()
                preferencesRepository.setLocationSharingPaused(currentUserId, false)
                _diagnosticsRefreshTick.value += 1
                locationSharingController?.refreshEnvironmentState()
                _statusMessage.value = if (!hasAnyLocationPermission(uiContext)) {
                    "Izinkan akses lokasi agar berbagi dapat dilanjutkan."
                } else if (!isLocationServicesEnabled(uiContext)) {
                    "Aktifkan layanan lokasi perangkat agar berbagi dapat dilanjutkan."
                } else {
                    "Berbagi lokasi dilanjutkan 📍"
                }
            }
        }
    }

    fun consumeLocationOneTimeNotice() {
        locationSharingController?.consumeOneTimeNotice()
    }

    fun selectLocationPrecision(precision: LocationPrecision) {
        viewModelScope.launch {
            preferencesRepository.setLocationPrecision(currentUserId, precision)
            locationSharingController?.resetWriteCursor()
            locationSharingController?.refreshEnvironmentState()
            _statusMessage.value = if (precision == LocationPrecision.APPROX) {
                "Presisi lokasi: Perkiraan (±500 m)"
            } else {
                "Presisi lokasi: Tepat"
            }
        }
    }

    fun disableLocationSharingAndDelete() {
        viewModelScope.launch {
            _isBusy.value = true
            preferencesRepository.setLocationSharingEnabled(currentUserId, false)
            preferencesRepository.setLocationSharingPaused(currentUserId, false)
            locationSharingController?.resetWriteCursor()
            locationSharingController?.refreshEnvironmentState()
            val code = preferencesRepository.getRoomCodeOnce(currentUserId)
            val deleteResult = if (code.isNotBlank() && locationRepository != null) {
                locationRepository.stopSharing(code)
            } else {
                Result.success(Unit)
            }
            _isBusy.value = false
            _diagnosticsRefreshTick.value += 1
            _statusMessage.value = if (deleteResult.isSuccess) {
                "Berbagi lokasi dimatikan & lokasimu dihapus"
            } else {
                deleteResult.exceptionOrNull()?.localizedMessage
                    ?: "Berbagi lokasi dimatikan, tetapi gagal menghapus lokasi di server."
            }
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
            locationSharingController?.setSession(currentUserId, "", null)
            locationSharingController?.resetWriteCursor()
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
                locationSharingController?.setSession("", "", null)
                locationSharingController?.resetWriteCursor()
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

    private data class LocationConsentSnapshot(
        val consentShown: Boolean,
        val consentPartnerUid: String,
        val permissionAsked: Boolean,
        val partnerUid: String,
    )

    private data class LocationPrefsSnapshot(
        val enabled: Boolean,
        val paused: Boolean,
        val precision: LocationPrecision,
        val consentShown: Boolean,
        val consentPartnerUid: String,
        val permissionAsked: Boolean,
        val partnerUid: String,
    )

    private data class LocationStateSnapshot(
        val prefs: LocationPrefsSnapshot,
        val permissionState: LocationPermissionState,
        val servicesEnabled: Boolean,
        val hasPartnerConsent: Boolean,
        val status: LocationSharingStatus,
    )
}
