package com.Tumbuhbersama.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.data.model.approximate
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.notifications.AppForegroundTracker
import com.google.firebase.Timestamp
import java.util.Date
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

const val LOCATION_UPDATE_INTERVAL_MS = 60_000L
const val LOCATION_MIN_WRITE_DISTANCE_METERS = 50.0
const val LOCATION_MAX_WRITE_INTERVAL_MS = 2L * 60L * 1000L
const val MAX_LOCATION_FIX_AGE_NANOS = 2L * 60L * 1_000_000_000L
const val MAX_SEED_ACCURACY_METERS = 1000f
const val CURRENT_LOCATION_TIMEOUT_MS = 10_000L

/**
 * Pure gate deciding whether a new location fix should be persisted to Firestore.
 *
 * Writes only on the initial point, when the distance moved exceeds [minDistanceMeters] (> 50 m),
 * or when elapsed time since the previous write exceeds [maxAgeMillis] (> 2 minutes).
 */
fun shouldWriteLocation(
    lastWrittenPoint: LatLngPoint?,
    lastWrittenAtMillis: Long,
    newPoint: LatLngPoint,
    nowMillis: Long,
    minDistanceMeters: Double = LOCATION_MIN_WRITE_DISTANCE_METERS,
    maxAgeMillis: Long = LOCATION_MAX_WRITE_INTERVAL_MS,
): Boolean {
    if (lastWrittenPoint == null || lastWrittenAtMillis <= 0L) return true
    if ((nowMillis - lastWrittenAtMillis) > maxAgeMillis) return true
    return haversineMeters(lastWrittenPoint, newPoint) > minDistanceMeters
}

/**
 * Pure age check for a location fix based on monotonic elapsed realtime nanoseconds.
 * Returns true only when the fix is strictly newer than [maxAgeNanos] (under 2 minutes).
 */
fun isLocationFixFresh(
    locationElapsedRealtimeNanos: Long,
    nowElapsedRealtimeNanos: Long,
    maxAgeNanos: Long = MAX_LOCATION_FIX_AGE_NANOS,
): Boolean {
    if (locationElapsedRealtimeNanos <= 0L || nowElapsedRealtimeNanos <= 0L) return false
    val ageNanos = nowElapsedRealtimeNanos - locationElapsedRealtimeNanos
    return ageNanos in 0L until maxAgeNanos
}

/**
 * Pure gate deciding whether a cached `lastLocation` is fresh (< 2 minutes) and accurate enough
 * (<= 1000 m) to seed an initial write immediately upon starting updates.
 */
fun shouldSeedLastLocation(
    locationElapsedRealtimeNanos: Long,
    nowElapsedRealtimeNanos: Long,
    hasAccuracy: Boolean,
    accuracyMeters: Float,
    maxAgeNanos: Long = MAX_LOCATION_FIX_AGE_NANOS,
    maxAccuracyMeters: Float = MAX_SEED_ACCURACY_METERS,
): Boolean {
    if (!isLocationFixFresh(locationElapsedRealtimeNanos, nowElapsedRealtimeNanos, maxAgeNanos)) {
        return false
    }
    if (!hasAccuracy || !accuracyMeters.isFinite() || accuracyMeters < 0f) {
        return false
    }
    return accuracyMeters <= maxAccuracyMeters
}

/**
 * Resolves the coordinate payload for the requested precision mode without mutating exact fixes
 * or leaking raw coordinates in approximate mode.
 */
fun preparePointForPrecision(
    lat: Double,
    lng: Double,
    precision: LocationPrecision,
): LatLngPoint = when (precision) {
    LocationPrecision.APPROX -> approximate(lat, lng)
    LocationPrecision.EXACT -> LatLngPoint(lat = lat, lng = lng)
}

/**
 * Foreground-only location capture controller backed by [FusedLocationProviderClient] and
 * [AppForegroundTracker]. Never uses background location permissions or foreground services,
 * stops updates immediately on `ON_STOP`, and restricts capture to 2-member rooms where the user
 * has explicitly consented for the current partner.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocationSharingController(
    private val appContext: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val locationRepositoryProvider: () -> LocationRepository?,
    private val scope: CoroutineScope,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeNanosProvider: () -> Long = { SystemClock.elapsedRealtimeNanos() },
    private val deviceTelemetryProvider: (Context) -> DeviceTelemetry = ::readDeviceTelemetry,
) : DefaultLifecycleObserver {

    private data class SessionKey(
        val uid: String = "",
        val roomCode: String = "",
        val partnerUid: String = "",
    )

    private data class ActiveConfig(
        val uid: String,
        val roomCode: String,
        val partnerUid: String,
        val precision: LocationPrecision,
    )

    private data class PrefsSnapshot(
        val enabled: Boolean,
        val paused: Boolean,
        val precision: LocationPrecision,
        val consentShown: Boolean,
        val consentPartnerUid: String,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val fusedClient: FusedLocationProviderClient? by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()
    }

    private val _session = MutableStateFlow(SessionKey())
    private val _partnerUid = MutableStateFlow("")
    val partnerUidFlow: StateFlow<String> = _partnerUid.asStateFlow()

    private val _oneTimeNotice = MutableStateFlow<String?>(null)
    val oneTimeNotice: StateFlow<String?> = _oneTimeNotice.asStateFlow()

    private val _lastSharedLocation = MutableStateFlow<SharedLocation?>(null)
    val lastSharedLocation: StateFlow<SharedLocation?> = _lastSharedLocation.asStateFlow()

    private val _environmentTick = MutableStateFlow(0)

    @Volatile
    private var started = false

    @Volatile
    private var lifecycleRegistered = false

    @Volatile
    private var updatesRegistered = false

    @Volatile
    private var partnerTransitionActive = false

    @Volatile
    private var activeConfig: ActiveConfig? = null

    private val writeStateLock = Any()
    private var lastWrittenPoint: LatLngPoint? = null
    private var lastWrittenAtMillis: Long = 0L
    private var lastHandledConsentMismatchKey: String = ""

    private val currentLocationLock = Any()
    private var currentLocationTokenSource: CancellationTokenSource? = null

    internal var locationWriterOverride: (suspend (
        roomCode: String,
        lat: Double,
        lng: Double,
        accuracyM: Double,
        precision: LocationPrecision,
    ) -> Result<Unit>)? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleLocationFix(location)
        }
    }

    fun start(lifecycleOwner: LifecycleOwner = ProcessLifecycleOwner.get()) {
        if (!lifecycleRegistered) {
            lifecycleRegistered = true
            mainHandler.post {
                runCatching { lifecycleOwner.lifecycle.addObserver(this) }
            }
        }
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        scope.launch {
            observeSharingPolicy()
        }
    }

    fun setSession(uid: String?, roomCode: String?, partnerUid: String? = null) {
        val cleanUid = uid.orEmpty().trim()
        val cleanRoom = roomCode.orEmpty().trim().uppercase()
        val cleanPartner = partnerUid.orEmpty().trim()
        val next = SessionKey(uid = cleanUid, roomCode = cleanRoom, partnerUid = cleanPartner)
        val previous = _session.value
        if (previous == next) return

        val sameUserAndRoom = previous.uid.isNotBlank() &&
            previous.uid == next.uid &&
            previous.roomCode.isNotBlank() &&
            previous.roomCode == next.roomCode
        val partnerRemovedLive = sameUserAndRoom &&
            previous.partnerUid.isNotBlank() &&
            next.partnerUid.isBlank()
        val partnerSwappedLive = sameUserAndRoom &&
            previous.partnerUid.isNotBlank() &&
            next.partnerUid.isNotBlank() &&
            previous.partnerUid != next.partnerUid

        activeConfig = null
        stopLocationUpdatesNow()
        resetWriteCursor()
        lastHandledConsentMismatchKey = ""
        if (partnerRemovedLive || partnerSwappedLive) {
            partnerTransitionActive = true
        }
        _partnerUid.value = cleanPartner
        _session.value = next

        if (partnerRemovedLive || partnerSwappedLive) {
            scope.launch {
                try {
                    handlePartnerTransition(
                        uid = next.uid,
                        roomCode = next.roomCode,
                        newPartnerUid = next.partnerUid,
                        wasRemoved = partnerRemovedLive,
                    )
                } finally {
                    partnerTransitionActive = false
                }
            }
        }
    }

    fun consumeOneTimeNotice() {
        _oneTimeNotice.value = null
    }

    fun refreshEnvironmentState() {
        _environmentTick.value += 1
    }

    fun resetWriteCursor() {
        synchronized(writeStateLock) {
            lastWrittenPoint = null
            lastWrittenAtMillis = 0L
        }
        _lastSharedLocation.value = null
    }

    override fun onStart(owner: LifecycleOwner) {
        refreshEnvironmentState()
    }

    override fun onStop(owner: LifecycleOwner) {
        activeConfig = null
        stopLocationUpdatesNow()
    }

    private suspend fun handlePartnerTransition(
        uid: String,
        roomCode: String,
        newPartnerUid: String,
        wasRemoved: Boolean,
    ) {
        val wasEnabled = preferencesRepository.getLocationSharingEnabledOnce(uid)
        val wasPaused = preferencesRepository.getLocationSharingPausedOnce(uid)
        if (wasEnabled) {
            runCatching { locationRepositoryProvider()?.stopSharing(roomCode) }
                .onFailure { if (it is CancellationException) throw it }
            if (!wasPaused) {
                preferencesRepository.setLocationSharingPaused(uid, true)
                _oneTimeNotice.value = if (wasRemoved) {
                    "Pasangan meninggalkan ruangan — berbagi lokasi dijeda dan lokasimu dihapus."
                } else {
                    "Pasangan di ruangan berubah — berbagi lokasi dijeda sampai kamu menyetujui ulang."
                }
            } else if (newPartnerUid.isNotBlank()) {
                _oneTimeNotice.value =
                    "Pasangan di ruangan berubah — persetujuan ulang diperlukan sebelum berbagi."
            }
        }
    }

    private suspend fun observeSharingPolicy() {
        val prefsFlow = _session.flatMapLatest { session ->
            if (session.uid.isBlank()) {
                flowOf(
                    PrefsSnapshot(
                        enabled = false,
                        paused = false,
                        precision = LocationPrecision.EXACT,
                        consentShown = false,
                        consentPartnerUid = "",
                    ),
                )
            } else {
                combine(
                    preferencesRepository.locationSharingEnabledFlow(session.uid),
                    preferencesRepository.locationSharingPausedFlow(session.uid),
                    preferencesRepository.locationPrecisionFlow(session.uid),
                    preferencesRepository.locationConsentShownFlow(session.uid),
                    preferencesRepository.locationConsentPartnerUidFlow(session.uid),
                ) { enabled, paused, precision, consentShown, consentPartnerUid ->
                    PrefsSnapshot(
                        enabled = enabled,
                        paused = paused,
                        precision = precision,
                        consentShown = consentShown,
                        consentPartnerUid = consentPartnerUid,
                    )
                }
            }
        }

        combine(
            _session,
            prefsFlow,
            AppForegroundTracker.isForeground,
            _environmentTick,
        ) { session, prefs, isForeground, _ ->
            val hasTwoMemberRoom = session.uid.isNotBlank() &&
                session.roomCode.matches(RoomRepository.ROOM_CODE_REGEX) &&
                session.partnerUid.isNotBlank()
            val hasPartnerConsent = hasConsentForCurrentPartner(
                consentShown = prefs.consentShown,
                consentedPartnerUid = prefs.consentPartnerUid,
                currentPartnerUid = session.partnerUid,
            )

            // Guard when reopening the app if sharing was left active for a partner who is now
            // absent or replaced while the app was closed.
            if (!partnerTransitionActive &&
                session.uid.isNotBlank() &&
                session.roomCode.matches(RoomRepository.ROOM_CODE_REGEX) &&
                prefs.enabled &&
                !prefs.paused
            ) {
                val mismatchKey = "${session.uid}|${session.roomCode}|${session.partnerUid}|${prefs.consentPartnerUid}"
                if ((!hasTwoMemberRoom || !hasPartnerConsent) && lastHandledConsentMismatchKey != mismatchKey) {
                    lastHandledConsentMismatchKey = mismatchKey
                    scope.launch {
                        runCatching { locationRepositoryProvider()?.stopSharing(session.roomCode) }
                            .onFailure { if (it is CancellationException) throw it }
                        preferencesRepository.setLocationSharingPaused(session.uid, true)
                        _oneTimeNotice.value = if (!hasTwoMemberRoom) {
                            "Pasangan belum ada di ruangan — berbagi lokasi dijeda dan lokasimu dihapus."
                        } else {
                            "Pasangan di ruangan berubah — berbagi lokasi dijeda sampai kamu menyetujui ulang."
                        }
                    }
                }
            }

            val canCollect = hasTwoMemberRoom &&
                prefs.enabled &&
                !prefs.paused &&
                hasPartnerConsent &&
                isForeground &&
                hasAnyLocationPermission(appContext) &&
                isLocationServicesEnabled(appContext)

            if (canCollect) {
                ActiveConfig(
                    uid = session.uid,
                    roomCode = session.roomCode,
                    partnerUid = session.partnerUid,
                    precision = prefs.precision,
                )
            } else {
                if (!prefs.enabled || prefs.paused || !hasTwoMemberRoom || !hasPartnerConsent) {
                    resetWriteCursor()
                }
                null
            }
        }.collectLatest { nextConfig ->
            val previousConfig = activeConfig
            if (nextConfig == null) {
                activeConfig = null
                stopLocationUpdatesNow()
                return@collectLatest
            }
            if (previousConfig?.precision != nextConfig.precision ||
                previousConfig.roomCode != nextConfig.roomCode ||
                previousConfig.uid != nextConfig.uid ||
                previousConfig.partnerUid != nextConfig.partnerUid
            ) {
                resetWriteCursor()
            }
            activeConfig = nextConfig
            startLocationUpdatesNow()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdatesNow() {
        val client = fusedClient ?: return
        if (!hasAnyLocationPermission(appContext)) return

        val request = buildLocationRequest()

        mainHandler.post {
            if (activeConfig == null) return@post
            if (!updatesRegistered) {
                runCatching {
                    client.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
                    updatesRegistered = true
                }.onFailure { err ->
                    Log.w(TAG, "Failed to start foreground location updates", err)
                }
            }
            runCatching {
                client.lastLocation
                    .addOnSuccessListener { cachedLocation ->
                        if (activeConfig == null) return@addOnSuccessListener
                        if (cachedLocation != null &&
                            shouldSeedLastLocation(
                                locationElapsedRealtimeNanos = cachedLocation.elapsedRealtimeNanos,
                                nowElapsedRealtimeNanos = elapsedRealtimeNanosProvider(),
                                hasAccuracy = cachedLocation.hasAccuracy(),
                                accuracyMeters = cachedLocation.accuracy,
                            )
                        ) {
                            handleLocationFix(cachedLocation)
                        } else {
                            requestOneFreshLocation(client)
                        }
                    }
                    .addOnFailureListener {
                        if (activeConfig != null) {
                            requestOneFreshLocation(client)
                        }
                    }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestOneFreshLocation(client: FusedLocationProviderClient) {
        if (activeConfig == null || !hasAnyLocationPermission(appContext)) return
        val tokenSource = synchronized(currentLocationLock) {
            currentLocationTokenSource?.cancel()
            CancellationTokenSource().also { currentLocationTokenSource = it }
        }
        val currentRequest = buildCurrentLocationRequest()
        runCatching {
            client.getCurrentLocation(currentRequest, tokenSource.token)
                .addOnSuccessListener { freshLocation ->
                    synchronized(currentLocationLock) {
                        if (currentLocationTokenSource === tokenSource) {
                            currentLocationTokenSource = null
                        }
                    }
                    if (freshLocation != null && activeConfig != null) {
                        handleLocationFix(freshLocation)
                    }
                }
                .addOnFailureListener {
                    synchronized(currentLocationLock) {
                        if (currentLocationTokenSource === tokenSource) {
                            currentLocationTokenSource = null
                        }
                    }
                }
                .addOnCanceledListener {
                    synchronized(currentLocationLock) {
                        if (currentLocationTokenSource === tokenSource) {
                            currentLocationTokenSource = null
                        }
                    }
                }
        }.onFailure {
            synchronized(currentLocationLock) {
                if (currentLocationTokenSource === tokenSource) {
                    currentLocationTokenSource = null
                }
            }
        }
    }

    private fun cancelPendingCurrentLocation() {
        synchronized(currentLocationLock) {
            currentLocationTokenSource?.cancel()
            currentLocationTokenSource = null
        }
    }

    private fun stopLocationUpdatesNow() {
        cancelPendingCurrentLocation()
        val client = fusedClient ?: return
        mainHandler.post {
            cancelPendingCurrentLocation()
            if (!updatesRegistered) return@post
            runCatching {
                client.removeLocationUpdates(locationCallback)
            }.onFailure { err ->
                Log.w(TAG, "Failed to stop foreground location updates", err)
            }
            updatesRegistered = false
        }
    }

    internal fun setActiveConfigForTest(
        uid: String,
        roomCode: String,
        partnerUid: String,
        precision: LocationPrecision = LocationPrecision.EXACT,
    ) {
        activeConfig = ActiveConfig(
            uid = uid,
            roomCode = roomCode,
            partnerUid = partnerUid,
            precision = precision,
        )
    }

    internal fun handleLocationFix(location: Location) {
        val config = activeConfig ?: return
        if (!AppForegroundTracker.isForeground.value) return
        if (!isLocationFixFresh(location.elapsedRealtimeNanos, elapsedRealtimeNanosProvider())) {
            return
        }
        val telemetry = runCatching { deviceTelemetryProvider(appContext) }
            .getOrDefault(DeviceTelemetry())
        val writer: suspend (String, Double, Double, Double, LocationPrecision) -> Result<Unit> =
            locationWriterOverride ?: run {
                val repo = locationRepositoryProvider() ?: return
                { code, outLat, outLng, outAccuracy, outPrecision ->
                    repo.updateMyLocation(
                        roomCode = code,
                        lat = outLat,
                        lng = outLng,
                        accuracyM = outAccuracy,
                        precision = outPrecision,
                        batteryLevel = telemetry.batteryLevel,
                        batteryCharging = telemetry.batteryCharging,
                        deviceName = telemetry.deviceName,
                    )
                }
            }

        val lat = location.latitude
        val lng = location.longitude
        if (!lat.isFinite() || lat !in -90.0..90.0 || !lng.isFinite() || lng !in -180.0..180.0) {
            return
        }

        val outgoingPoint = preparePointForPrecision(lat, lng, config.precision)
        val accuracyM = if (location.hasAccuracy() && location.accuracy.isFinite()) {
            location.accuracy.toDouble().coerceAtLeast(0.0)
        } else {
            100.0
        }
        val nowMillis = clockMillis()

        val previousPoint: LatLngPoint?
        val previousTime: Long
        synchronized(writeStateLock) {
            previousPoint = lastWrittenPoint
            previousTime = lastWrittenAtMillis
            if (!shouldWriteLocation(previousPoint, previousTime, outgoingPoint, nowMillis)) {
                return
            }
            lastWrittenPoint = outgoingPoint
            lastWrittenAtMillis = nowMillis
        }

        scope.launch {
            val result = writer(
                config.roomCode,
                outgoingPoint.lat,
                outgoingPoint.lng,
                accuracyM,
                config.precision,
            )
            if (result.isSuccess) {
                val activeNow = activeConfig
                if (activeNow != null &&
                    activeNow.uid == config.uid &&
                    activeNow.roomCode == config.roomCode
                ) {
                    _lastSharedLocation.value = SharedLocation(
                        id = config.uid,
                        uid = config.uid,
                        lat = outgoingPoint.lat,
                        lng = outgoingPoint.lng,
                        accuracyM = accuracyM,
                        precision = config.precision.id,
                        batteryLevel = telemetry.batteryLevel,
                        batteryCharging = telemetry.batteryCharging,
                        deviceName = telemetry.deviceName,
                        updatedAt = Timestamp(Date(nowMillis)),
                    )
                }
            } else {
                synchronized(writeStateLock) {
                    if (lastWrittenAtMillis == nowMillis && lastWrittenPoint == outgoingPoint) {
                        lastWrittenPoint = previousPoint
                        lastWrittenAtMillis = previousTime
                    }
                }
            }
        }
    }

    internal companion object {
        const val TAG = "LocationSharingCtrl"

        fun buildLocationRequest(): LocationRequest =
            LocationRequest.Builder(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                LOCATION_UPDATE_INTERVAL_MS,
            )
                .setMinUpdateDistanceMeters(0f)
                .setMinUpdateIntervalMillis(LOCATION_UPDATE_INTERVAL_MS)
                .build()

        fun buildCurrentLocationRequest(): CurrentLocationRequest =
            CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setMaxUpdateAgeMillis(0L)
                .setDurationMillis(CURRENT_LOCATION_TIMEOUT_MS)
                .build()
    }
}
