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
            delay(50)
            assertEquals("", controller.partnerUidFlow.value)
            assertTrue(prefs.getLocationSharingPausedOnce(uid))
            assertNotNull(controller.oneTimeNotice.value)
            controller.consumeOneTimeNotice()
            assertNull(controller.oneTimeNotice.value)

            // Re-enable active state with partner_bob, then swap directly to partner_charlie
            prefs.setLocationSharingPaused(uid, false)
            controller.setSession(uid, "K7M9P2", "partner_bob")
            controller.setSession(uid, "K7M9P2", "partner_charlie")
            delay(50)
            assertEquals("partner_charlie", controller.partnerUidFlow.value)
            assertTrue(prefs.getLocationSharingPausedOnce(uid))
            assertNotNull(controller.oneTimeNotice.value)
        } finally {
            scope.cancel()
            prefs.clearUserData(uid)
        }
    }
}
