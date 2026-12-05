package com.Tumbuhbersama.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.Tumbuhbersama.data.LocationRepository
import com.Tumbuhbersama.data.RoomRepository
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.approximate
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.notifications.AppForegroundTracker
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

const val LOCATION_UPDATE_INTERVAL_MS = 60_000L
const val LOCATION_MIN_UPDATE_DISTANCE_METERS = 50f
const val LOCATION_MIN_WRITE_DISTANCE_METERS = 50.0
const val LOCATION_MAX_WRITE_INTERVAL_MS = 2L * 60L * 1000L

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
 * and stops updates immediately on `ON_STOP`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocationSharingController(
    private val appContext: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val locationRepositoryProvider: () -> LocationRepository?,
    private val scope: CoroutineScope,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : DefaultLifecycleObserver {

    private data class SessionKey(
        val uid: String = "",
        val roomCode: String = "",
    )

    private data class ActiveConfig(
        val uid: String,
        val roomCode: String,
        val precision: LocationPrecision,
    )

    private data class PrefsSnapshot(
        val enabled: Boolean,
        val paused: Boolean,
        val precision: LocationPrecision,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val fusedClient: FusedLocationProviderClient? by lazy {
        runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()
    }

    private val _session = MutableStateFlow(SessionKey())
    private val _environmentTick = MutableStateFlow(0)

    @Volatile
    private var started = false

    @Volatile
    private var lifecycleRegistered = false

    @Volatile
    private var updatesRegistered = false

    @Volatile
    private var activeConfig: ActiveConfig? = null

    private val writeStateLock = Any()
    private var lastWrittenPoint: LatLngPoint? = null
    private var lastWrittenAtMillis: Long = 0L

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

    fun setSession(uid: String?, roomCode: String?) {
        val cleanUid = uid.orEmpty().trim()
        val cleanRoom = roomCode.orEmpty().trim().uppercase()
        val next = SessionKey(uid = cleanUid, roomCode = cleanRoom)
        if (_session.value != next) {
            resetWriteCursor()
            _session.value = next
        }
    }

    fun refreshEnvironmentState() {
        _environmentTick.value += 1
    }

    fun resetWriteCursor() {
        synchronized(writeStateLock) {
            lastWrittenPoint = null
            lastWrittenAtMillis = 0L
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        refreshEnvironmentState()
    }

    override fun onStop(owner: LifecycleOwner) {
        activeConfig = null
        stopLocationUpdatesNow()
    }

    private suspend fun observeSharingPolicy() {
        val prefsFlow = _session.flatMapLatest { session ->
            if (session.uid.isBlank()) {
                flowOf(PrefsSnapshot(enabled = false, paused = false, precision = LocationPrecision.EXACT))
            } else {
                combine(
                    preferencesRepository.locationSharingEnabledFlow(session.uid),
                    preferencesRepository.locationSharingPausedFlow(session.uid),
                    preferencesRepository.locationPrecisionFlow(session.uid),
                ) { enabled, paused, precision ->
                    PrefsSnapshot(enabled = enabled, paused = paused, precision = precision)
                }
            }
        }

        combine(
            _session,
            prefsFlow,
            AppForegroundTracker.isForeground,
            _environmentTick,
        ) { session, prefs, isForeground, _ ->
            val canCollect = session.uid.isNotBlank() &&
                session.roomCode.matches(RoomRepository.ROOM_CODE_REGEX) &&
                prefs.enabled &&
                !prefs.paused &&
                isForeground &&
                hasAnyLocationPermission(appContext) &&
                isLocationServicesEnabled(appContext)
            if (canCollect) {
                ActiveConfig(
                    uid = session.uid,
                    roomCode = session.roomCode,
                    precision = prefs.precision,
                )
            } else {
                if (!prefs.enabled) {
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
                previousConfig.uid != nextConfig.uid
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

        val request = LocationRequest.Builder(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            LOCATION_UPDATE_INTERVAL_MS,
        )
            .setMinUpdateDistanceMeters(LOCATION_MIN_UPDATE_DISTANCE_METERS)
            .setMinUpdateIntervalMillis(LOCATION_UPDATE_INTERVAL_MS)
            .build()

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
            // Seed with cached fix if valid so the partner sees a fresh point immediately upon enable.
            runCatching {
                client.lastLocation.addOnSuccessListener { cachedLocation ->
                    if (cachedLocation != null && activeConfig != null) {
                        handleLocationFix(cachedLocation)
                    }
                }
            }
        }
    }

    private fun stopLocationUpdatesNow() {
        val client = fusedClient ?: return
        mainHandler.post {
            if (!updatesRegistered) return@post
            runCatching {
                client.removeLocationUpdates(locationCallback)
            }.onFailure { err ->
                Log.w(TAG, "Failed to stop foreground location updates", err)
            }
            updatesRegistered = false
        }
    }

    private fun handleLocationFix(location: Location) {
        val config = activeConfig ?: return
        if (!AppForegroundTracker.isForeground.value) return
        val repo = locationRepositoryProvider() ?: return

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
            val result = repo.updateMyLocation(
                roomCode = config.roomCode,
                lat = outgoingPoint.lat,
                lng = outgoingPoint.lng,
                accuracyM = accuracyM,
                precision = config.precision,
            )
            if (result.isFailure) {
                synchronized(writeStateLock) {
                    if (lastWrittenAtMillis == nowMillis && lastWrittenPoint == outgoingPoint) {
                        lastWrittenPoint = previousPoint
                        lastWrittenAtMillis = previousTime
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "LocationSharingCtrl"
    }
}
