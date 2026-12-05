package com.Tumbuhbersama

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.Tumbuhbersama.data.UserPreferencesRepository
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingController
import com.Tumbuhbersama.location.computeLocationPermissionState
import com.Tumbuhbersama.location.hasAnyLocationPermission
import com.Tumbuhbersama.location.isLocationServicesEnabled
import android.location.Location
import com.Tumbuhbersama.location.CURRENT_LOCATION_TIMEOUT_MS
import com.Tumbuhbersama.location.LOCATION_MAX_WRITE_INTERVAL_MS
import com.Tumbuhbersama.location.LOCATION_UPDATE_INTERVAL_MS
import com.Tumbuhbersama.location.MAX_LOCATION_FIX_AGE_NANOS
import com.Tumbuhbersama.location.DeviceTelemetry
import com.Tumbuhbersama.location.readDeviceTelemetry
import com.google.android.gms.location.Priority
import com.Tumbuhbersama.notifications.AppForegroundTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocationSharingRobolectricTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    @Test
    fun hasAnyLocationPermission_acceptsEitherCoarseOrFineLocation() {
        assertFalse(hasAnyLocationPermission(app))

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(hasAnyLocationPermission(app))
        assertEquals(
            LocationPermissionState.Granted,
            computeLocationPermissionState(app, hasAskedBefore = true),
        )

        Shadows.shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertFalse(hasAnyLocationPermission(app))
        assertEquals(
            LocationPermissionState.PermanentlyDenied,
            computeLocationPermissionState(app, hasAskedBefore = true),
        )
        assertEquals(
            LocationPermissionState.CanAsk,
            computeLocationPermissionState(app, hasAskedBefore = false),
        )

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(hasAnyLocationPermission(app))
    }

    @Test
    fun isLocationServicesEnabled_reflectsSystemLocationProviderToggle() {
        val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        Shadows.shadowOf(locationManager).setLocationEnabled(false)
        assertFalse(isLocationServicesEnabled(app))

        Shadows.shadowOf(locationManager).setLocationEnabled(true)
        assertTrue(isLocationServicesEnabled(app))
    }

    @Test
    fun locationSharingController_handlesForegroundAndOnStopTransitionsSafely() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = LocationSharingController(
                appContext = app,
                preferencesRepository = UserPreferencesRepository(app),
                locationRepositoryProvider = { null },
                scope = scope,
            )
            val owner = object : LifecycleOwner {
                val registry = LifecycleRegistry(this)
                override val lifecycle: Lifecycle get() = registry
            }
            AppForegroundTracker.onStart(owner)
            controller.setSession("uid_1", "K7M9P2", "partner_1")
            controller.onStart(owner)
            controller.onStop(owner)
            AppForegroundTracker.onStop(owner)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun setSession_pausesSharingAndEmitsNoticeWhenPartnerLeavesOrChanges() = runBlocking {
        val prefs = UserPreferencesRepository(app)
        val uid = "loc_ctrl_partner_test"
        prefs.clearUserData(uid)
        prefs.setLocationSharingEnabled(uid, true)
        prefs.setLocationSharingPaused(uid, false)
        prefs.setLocationConsentShown(uid, true)
        prefs.setLocationConsentPartnerUid(uid, "partner_bob")

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = LocationSharingController(
                appContext = app,
                preferencesRepository = prefs,
                locationRepositoryProvider = { null },
                scope = scope,
            )
            controller.setSession(uid, "K7M9P2", "partner_bob")
            assertEquals("partner_bob", controller.partnerUidFlow.value)

            // Partner leaves -> paused becomes true + one-time notice emitted
            controller.setSession(uid, "K7M9P2", null)
            repeat(40) {
                if (controller.oneTimeNotice.value != null) return@repeat
                delay(25)
            }
            assertEquals("", controller.partnerUidFlow.value)
            assertTrue(prefs.getLocationSharingPausedOnce(uid))
            assertNotNull(controller.oneTimeNotice.value)
            controller.consumeOneTimeNotice()
            assertNull(controller.oneTimeNotice.value)

            // Re-enable active state with partner_bob, then swap directly to partner_charlie
            prefs.setLocationSharingPaused(uid, false)
            controller.setSession(uid, "K7M9P2", "partner_bob")
            controller.setSession(uid, "K7M9P2", "partner_charlie")
            repeat(40) {
                if (controller.oneTimeNotice.value != null) return@repeat
                delay(25)
            }
            assertEquals("partner_charlie", controller.partnerUidFlow.value)
            assertTrue(prefs.getLocationSharingPausedOnce(uid))
            assertNotNull(controller.oneTimeNotice.value)
        } finally {
            scope.cancel()
            prefs.clearUserData(uid)
        }
    }

    @Test
    fun locationRequestConfigs_matchStationaryAndFreshFixRequirements() {
        val request = LocationSharingController.buildLocationRequest()
        assertEquals(0f, request.minUpdateDistanceMeters, 0f)
        assertEquals(LOCATION_UPDATE_INTERVAL_MS, request.intervalMillis)
        assertEquals(Priority.PRIORITY_BALANCED_POWER_ACCURACY, request.priority)

        val currentRequest = LocationSharingController.buildCurrentLocationRequest()
        assertEquals(Priority.PRIORITY_BALANCED_POWER_ACCURACY, currentRequest.priority)
        assertEquals(0L, currentRequest.maxUpdateAgeMillis)
        assertEquals(CURRENT_LOCATION_TIMEOUT_MS, currentRequest.durationMillis)
    }

    @Test
    fun handleLocationFix_writesStationaryUserInitiallyAndAfterTwoMinutes_dropsStaleFixes() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        var currentWallMillis = 1_700_000_000_000L
        var currentElapsedNanos = 500_000_000_000L
        var writeCount = 0

        try {
            val controller = LocationSharingController(
                appContext = app,
                preferencesRepository = UserPreferencesRepository(app),
                locationRepositoryProvider = { null },
                scope = scope,
                clockMillis = { currentWallMillis },
                elapsedRealtimeNanosProvider = { currentElapsedNanos },
            )
            controller.locationWriterOverride = { _, _, _, _, _ ->
                writeCount += 1
                Result.success(Unit)
            }
            AppForegroundTracker.onStart(owner)
            controller.setActiveConfigForTest("uid_1", "K7M9P2", "partner_1")

            fun makeFix(ageNanos: Long): Location = Location("fused").apply {
                latitude = -6.2088
                longitude = 106.8456
                accuracy = 20f
                elapsedRealtimeNanos = currentElapsedNanos - ageNanos
            }

            // Initial stationary fix -> writes (1)
            controller.handleLocationFix(makeFix(ageNanos = 5_000_000_000L))
            assertEquals(1, writeCount)

            // 60 seconds later, still stationary -> throttled (still 1)
            currentWallMillis += 60_000L
            currentElapsedNanos += 60_000_000_000L
            controller.handleLocationFix(makeFix(ageNanos = 1_000_000_000L))
            assertEquals(1, writeCount)

            // > 2 minutes later, still stationary -> writes again (2)
            currentWallMillis += LOCATION_MAX_WRITE_INTERVAL_MS - 60_000L + 1L
            currentElapsedNanos += (LOCATION_MAX_WRITE_INTERVAL_MS - 60_000L + 1L) * 1_000_000L
            controller.handleLocationFix(makeFix(ageNanos = 1_000_000_000L))
            assertEquals(2, writeCount)

            // Another > 2 minutes later, but incoming fix itself is >= 2 minutes old -> dropped (still 2)
            currentWallMillis += LOCATION_MAX_WRITE_INTERVAL_MS + 5_000L
            currentElapsedNanos += (LOCATION_MAX_WRITE_INTERVAL_MS + 5_000L) * 1_000_000L
            controller.handleLocationFix(makeFix(ageNanos = MAX_LOCATION_FIX_AGE_NANOS))
            assertEquals(2, writeCount)

            controller.handleLocationFix(makeFix(ageNanos = MAX_LOCATION_FIX_AGE_NANOS + 10_000_000_000L))
            assertEquals(2, writeCount)
        } finally {
            AppForegroundTracker.onStop(owner)
            scope.cancel()
        }
    }

    @Test
    fun handleLocationFix_recordsDeviceTelemetryOnLastSharedLocation() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        val currentElapsedNanos = 500_000_000_000L

        try {
            val controller = LocationSharingController(
                appContext = app,
                preferencesRepository = UserPreferencesRepository(app),
                locationRepositoryProvider = { null },
                scope = scope,
                clockMillis = { 1_700_000_000_000L },
                elapsedRealtimeNanosProvider = { currentElapsedNanos },
                deviceTelemetryProvider = {
                    DeviceTelemetry(
                        batteryLevel = 78,
                        batteryCharging = true,
                        deviceName = "Samsung Galaxy S25",
                    )
                },
            )
            controller.locationWriterOverride = { _, _, _, _, _ -> Result.success(Unit) }
            AppForegroundTracker.onStart(owner)
            controller.setActiveConfigForTest("uid_1", "K7M9P2", "partner_1")

            val fix = Location("fused").apply {
                latitude = -6.2088
                longitude = 106.8456
                accuracy = 14f
                elapsedRealtimeNanos = currentElapsedNanos - 2_000_000_000L
            }
            controller.handleLocationFix(fix)

            val shared = controller.lastSharedLocation.value
            assertNotNull(shared)
            assertEquals(78, shared?.batteryLevel)
            assertTrue(shared?.batteryCharging == true)
            assertEquals("Samsung Galaxy S25", shared?.deviceName)

            val readLocal = readDeviceTelemetry(app)
            assertTrue(readLocal.deviceName.isNotBlank())
        } finally {
            AppForegroundTracker.onStop(owner)
            scope.cancel()
        }
    }
}
