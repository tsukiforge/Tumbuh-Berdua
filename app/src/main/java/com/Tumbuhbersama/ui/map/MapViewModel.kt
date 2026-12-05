package com.Tumbuhbersama.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationConstants
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.Room
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.location.CURRENT_LOCATION_TIMEOUT_MS
import com.Tumbuhbersama.location.DeviceTelemetry
import com.Tumbuhbersama.location.LocationSharingController
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.hasConsentForCurrentPartner
import com.Tumbuhbersama.location.isLocationFixFresh
import com.Tumbuhbersama.location.isLocationServicesEnabled
import com.Tumbuhbersama.location.readDeviceTelemetry
import com.Tumbuhbersama.location.resolveLocationSharingStatus
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MyMapSnapshot(
    val point: LatLngPoint,
    val accuracyM: Double = 0.0,
    val precision: String = LocationPrecision.EXACT.id,
    val isLocalOnly: Boolean = true,
    val updatedAtMillis: Long = 0L,
)

data class MapUiState(
    val roomCode: String = "",
    val hasPartnerInRoom: Boolean = false,
    val myName: String = "Kamu",
    val myAvatarColorIndex: Int = 0,
    val myPoint: LatLngPoint? = null,
    val mySharingActive: Boolean = false,
    val myAccuracyM: Double = 0.0,
    val myPrecision: String = LocationPrecision.EXACT.id,
    val myIsLocalOnly: Boolean = true,
    val myUpdatedAtMillis: Long = 0L,
    val myBatteryLevel: Int = LocationConstants.BATTERY_LEVEL_UNKNOWN,
    val myBatteryCharging: Boolean = false,
    val myDeviceName: String = "",
    val partnerName: String = "Pasangan",
    val partnerAvatarColorIndex: Int = 1,
    val partnerLocation: SharedLocation? = null,
    val header: MapHeaderPresentation = MapHeaderPresentation(
        distanceText = null,
        partnerStatusText = "Pasangan belum membagikan lokasi",
        showSettingsHint = true,
        settingsHintText = "Nyalakan berbagi lokasi untuk melihat jarak",
        isPartnerStale = false,
        canShowPartnerMarker = false,
    ),
)

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(
    private val appContext: Context,
    roomCode: String,
    private val currentUserId: String,
    private val roomRepository: RoomRepository,
    private val locationRepository: LocationRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val locationSharingController: LocationSharingController,
    private val activeRoomFlow: StateFlow<Room?>,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeNanosProvider: () -> Long = { SystemClock.elapsedRealtimeNanos() },
) : ViewModel() {

    private val normalizedRoomCode = roomCode.trim().uppercase()
    private val _fallbackRoom = MutableStateFlow<Room?>(null)
    private val _fetchedMySharedLocation = MutableStateFlow<SharedLocation?>(null)
    private val _localMySnapshot = MutableStateFlow<MyMapSnapshot?>(null)
    private val _localTelemetry = MutableStateFlow(
        runCatching { readDeviceTelemetry(appContext) }.getOrDefault(DeviceTelemetry()),
    )
    private val _refreshTick = MutableStateFlow(0)
    private val _clockTickMillis = MutableStateFlow(clockMillis())

    private val fusedClient: FusedLocationProviderClient? by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()
    }
    private val localTokenLock = Any()
    private var localTokenSource: CancellationTokenSource? = null

    private val effectiveRoomFlow: StateFlow<Room?> = combine(
        activeRoomFlow,
        _fallbackRoom,
    ) { active, fallback ->
        active?.takeIf { it.roomCode.equals(normalizedRoomCode, ignoreCase = true) } ?: fallback
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = activeRoomFlow.value?.takeIf {
            it.roomCode.equals(normalizedRoomCode, ignoreCase = true)
        },
    )

    private val partnerUidFlow: StateFlow<String?> = effectiveRoomFlow
        .map { room ->
            room?.memberUids
                ?.takeIf { it.size == 2 }
                ?.firstOrNull { it != currentUserId }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    // Single Firestore listener on MapScreen: observePartnerLocation only.
    private val partnerLocationFlow: StateFlow<SharedLocation?> = partnerUidFlow
        .flatMapLatest { partnerUid ->
            if (partnerUid.isNullOrBlank()) {
                flowOf(null)
            } else {
                locationRepository.observePartnerLocation(normalizedRoomCode, partnerUid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing partner location in $normalizedRoomCode", firestoreError ?: error)
                        emit(null)
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    private val sharingPrefsFlow = combine(
        preferencesRepository.locationSharingEnabledFlow(currentUserId),
        preferencesRepository.locationSharingPausedFlow(currentUserId),
        preferencesRepository.locationConsentShownFlow(currentUserId),
        preferencesRepository.locationConsentPartnerUidFlow(currentUserId),
    ) { enabled, paused, consentShown, consentPartnerUid ->
        SharingPrefsSnapshot(
            enabled = enabled,
            paused = paused,
            consentShown = consentShown,
            consentPartnerUid = consentPartnerUid,
        )
    }

    private val mySharingActiveFlow: StateFlow<Boolean> = combine(
        sharingPrefsFlow,
        partnerUidFlow,
        _refreshTick,
    ) { prefs, partnerUid, _ ->
        val hasPermission = hasAnyLocationPermission(appContext)
        val servicesEnabled = isLocationServicesEnabled(appContext)
        val hasPartnerConsent = hasConsentForCurrentPartner(
            consentShown = prefs.consentShown,
            consentedPartnerUid = prefs.consentPartnerUid,
            currentPartnerUid = partnerUid,
        )
        resolveLocationSharingStatus(
            enabled = prefs.enabled,
            paused = prefs.paused,
            hasPermission = hasPermission,
            locationServicesEnabled = servicesEnabled,
            hasPartner = !partnerUid.isNullOrBlank(),
            hasConsentForPartner = hasPartnerConsent,
        ) == LocationSharingStatus.ACTIVE
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = false,
    )

    private val mySnapshotFlow: StateFlow<MyMapSnapshot?> = combine(
        mySharingActiveFlow,
        locationSharingController.lastSharedLocation,
        _fetchedMySharedLocation,
        _localMySnapshot,
    ) { sharingActive, controllerSharedDoc, fetchedSharedDoc, localSnapshot ->
        if (sharingActive) {
            val sharedDoc = controllerSharedDoc?.takeIf { it.uid == currentUserId } ?: fetchedSharedDoc
            sharedDoc?.let {
                MyMapSnapshot(
                    point = it.toLatLng(),
                    accuracyM = it.accuracyM,
                    precision = it.precision,
                    isLocalOnly = false,
                    updatedAtMillis = it.updatedAtMillis(),
                )
            }
        } else {
            localSnapshot
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    private val partnerAndTimeFlow = combine(
        partnerLocationFlow,
        _clockTickMillis,
        _localTelemetry,
    ) { partnerLoc, nowMs, telemetry ->
        Triple(partnerLoc, nowMs, telemetry)
    }

    val uiState: StateFlow<MapUiState> = combine(
        effectiveRoomFlow,
        mySharingActiveFlow,
        mySnapshotFlow,
        partnerAndTimeFlow,
    ) { room, mySharingActive, mySnapshot, (partnerLoc, nowMs, localTelemetry) ->
        val partnerUid = room?.memberUids
            ?.takeIf { it.size == 2 }
            ?.firstOrNull { it != currentUserId }
        val hasPartnerInRoom = !partnerUid.isNullOrBlank()
        val meMember = room?.memberOf(currentUserId)
        val partnerMember = partnerUid?.let { room.members[it] }
        val myName = meMember?.nickname?.trim()?.ifBlank { null } ?: "Kamu"
        val myColor = meMember?.avatarColorIndex?.toInt() ?: 0
        val partnerName = partnerMember?.nickname?.trim()?.ifBlank { null } ?: "Pasangan"
        val partnerColor = partnerMember?.avatarColorIndex?.toInt() ?: 1
        val effectivePartnerLoc = if (hasPartnerInRoom) partnerLoc else null
        val myPoint = mySnapshot?.point

        val header = mapToMapHeaderPresentation(
            hasPartnerInRoom = hasPartnerInRoom,
            partnerName = partnerName,
            partnerLocation = effectivePartnerLoc,
            myPoint = myPoint,
            mySharingActive = mySharingActive,
            nowMillis = nowMs,
        )
        MapUiState(
            roomCode = normalizedRoomCode,
            hasPartnerInRoom = hasPartnerInRoom,
            myName = myName,
            myAvatarColorIndex = myColor,
            myPoint = myPoint,
            mySharingActive = mySharingActive,
            myAccuracyM = mySnapshot?.accuracyM ?: 0.0,
            myPrecision = mySnapshot?.precision ?: LocationPrecision.EXACT.id,
            myIsLocalOnly = mySnapshot?.isLocalOnly ?: !mySharingActive,
            myUpdatedAtMillis = mySnapshot?.updatedAtMillis ?: 0L,
            myBatteryLevel = localTelemetry.batteryLevel,
            myBatteryCharging = localTelemetry.batteryCharging,
            myDeviceName = localTelemetry.deviceName,
            partnerName = partnerName,
            partnerAvatarColorIndex = partnerColor,
            partnerLocation = effectivePartnerLoc,
            header = header,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MapUiState(roomCode = normalizedRoomCode),
    )

    init {
        loadFallbackRoomIfNeeded()
        observeMyPositionSources()
        startClockTicker()
    }

    private fun loadFallbackRoomIfNeeded() {
        viewModelScope.launch {
            if (effectiveRoomFlow.value == null) {
                _fallbackRoom.value = roomRepository.getRoomOnce(normalizedRoomCode)
            }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                delay(CLOCK_TICK_MS)
                _clockTickMillis.value = clockMillis()
                _localTelemetry.value =
                    runCatching { readDeviceTelemetry(appContext) }.getOrDefault(_localTelemetry.value)
            }
        }
    }

    private fun observeMyPositionSources() {
        viewModelScope.launch {
            combine(mySharingActiveFlow, _refreshTick) { sharingActive, _ -> sharingActive }
                .collect { sharingActive ->
                    if (sharingActive) {
                        cancelLocalLocationRequest()
                        _localMySnapshot.value = null
                        if (locationSharingController.lastSharedLocation.value == null) {
                            _fetchedMySharedLocation.value =
                                locationRepository.getMyLocationOnce(normalizedRoomCode)
                        }
                    } else {
                        _fetchedMySharedLocation.value = null
                        fetchLocalOneShotPositionIfPermitted()
                    }
                }
        }
    }

    fun refreshEnvironment() {
        _refreshTick.value += 1
        _clockTickMillis.value = clockMillis()
        _localTelemetry.value =
            runCatching { readDeviceTelemetry(appContext) }.getOrDefault(_localTelemetry.value)
    }

    /**
     * Fetches a local-only one-shot position when sharing is OFF so the user can see their own
     * distance to their partner on the map without ever uploading their coordinates.
     */
    @SuppressLint("MissingPermission")
    private fun fetchLocalOneShotPositionIfPermitted() {
        if (!hasAnyLocationPermission(appContext) || !isLocationServicesEnabled(appContext)) {
            _localMySnapshot.value = null
            return
        }
        val client = fusedClient ?: return
        runCatching {
            client.lastLocation
                .addOnSuccessListener { cached ->
                    if (mySharingActiveFlow.value) return@addOnSuccessListener
                    val nowNanos = elapsedRealtimeNanosProvider()
                    if (cached != null && isLocationFixFresh(cached.elapsedRealtimeNanos, nowNanos)) {
                        val lat = cached.latitude
                        val lng = cached.longitude
                        if (lat.isFinite() && lat in -90.0..90.0 && lng.isFinite() && lng in -180.0..180.0) {
                            _localMySnapshot.value = MyMapSnapshot(
                                point = LatLngPoint(lat, lng),
                                accuracyM = if (cached.hasAccuracy() && cached.accuracy.isFinite()) {
                                    cached.accuracy.toDouble().coerceAtLeast(0.0)
                                } else {
                                    0.0
                                },
                                precision = LocationPrecision.EXACT.id,
                                isLocalOnly = true,
                                updatedAtMillis = clockMillis(),
                            )
                            return@addOnSuccessListener
                        }
                    }
                    requestOneShotFreshLocalPosition(client)
                }
                .addOnFailureListener {
                    if (!mySharingActiveFlow.value) {
                        requestOneShotFreshLocalPosition(client)
                    }
                }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestOneShotFreshLocalPosition(client: FusedLocationProviderClient) {
        if (mySharingActiveFlow.value || !hasAnyLocationPermission(appContext)) return
        val tokenSource = synchronized(localTokenLock) {
            localTokenSource?.cancel()
            CancellationTokenSource().also { localTokenSource = it }
        }
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(0L)
            .setDurationMillis(CURRENT_LOCATION_TIMEOUT_MS)
            .build()
        runCatching {
            client.getCurrentLocation(request, tokenSource.token)
                .addOnSuccessListener { fresh ->
                    synchronized(localTokenLock) {
                        if (localTokenSource === tokenSource) {
                            localTokenSource = null
                        }
                    }
                    if (mySharingActiveFlow.value || fresh == null) return@addOnSuccessListener
                    if (!isLocationFixFresh(fresh.elapsedRealtimeNanos, elapsedRealtimeNanosProvider())) {
                        return@addOnSuccessListener
                    }
                    val lat = fresh.latitude
                    val lng = fresh.longitude
                    if (lat.isFinite() && lat in -90.0..90.0 && lng.isFinite() && lng in -180.0..180.0) {
                        _localMySnapshot.value = MyMapSnapshot(
                            point = LatLngPoint(lat, lng),
                            accuracyM = if (fresh.hasAccuracy() && fresh.accuracy.isFinite()) {
                                fresh.accuracy.toDouble().coerceAtLeast(0.0)
                            } else {
                                0.0
                            },
                            precision = LocationPrecision.EXACT.id,
                            isLocalOnly = true,
                            updatedAtMillis = clockMillis(),
                        )
                    }
                }
                .addOnFailureListener {
                    synchronized(localTokenLock) {
                        if (localTokenSource === tokenSource) {
                            localTokenSource = null
                        }
                    }
                }
        }
    }

    private fun cancelLocalLocationRequest() {
        synchronized(localTokenLock) {
            localTokenSource?.cancel()
            localTokenSource = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelLocalLocationRequest()
    }

    private data class SharingPrefsSnapshot(
        val enabled: Boolean,
        val paused: Boolean,
        val consentShown: Boolean,
        val consentPartnerUid: String,
    )

    private companion object {
        const val TAG = "MapVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val CLOCK_TICK_MS = 30_000L
    }
}
