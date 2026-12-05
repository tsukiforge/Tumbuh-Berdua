package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.approximate
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.location.LOCATION_MAX_WRITE_INTERVAL_MS
import com.Tumbuhbersama.location.LocationPermissionState
import com.Tumbuhbersama.location.LocationSharingStatus
import com.Tumbuhbersama.location.MAX_LOCATION_FIX_AGE_NANOS
import com.Tumbuhbersama.location.MAX_SEED_ACCURACY_METERS
import com.Tumbuhbersama.location.hasConsentForCurrentPartner
import com.Tumbuhbersama.location.isLocationFixFresh
import com.Tumbuhbersama.location.preparePointForPrecision
import com.Tumbuhbersama.location.resolveLocationPermissionState
import com.Tumbuhbersama.location.resolveLocationSharingStatus
import com.Tumbuhbersama.location.shouldSeedLastLocation
import com.Tumbuhbersama.location.shouldWriteLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSharingUnitTest {

    @Test
    fun shouldWriteLocation_writesOnInitialFix() {
        val point = LatLngPoint(-6.2088, 106.8456)
        assertTrue(
            shouldWriteLocation(
                lastWrittenPoint = null,
                lastWrittenAtMillis = 0L,
                newPoint = point,
                nowMillis = 1_000_000L,
            ),
        )
        assertTrue(
            shouldWriteLocation(
                lastWrittenPoint = point,
                lastWrittenAtMillis = 0L,
                newPoint = point,
                nowMillis = 1_000_000L,
            ),
        )
    }

    @Test
    fun shouldWriteLocation_skipsSmallMoveWithinTwoMinutesAndWritesPastThresholds() {
        val origin = LatLngPoint(-6.208800, 106.845600)
        val t0 = 1_700_000_000_000L

        // ~33 m north (0.0003 deg lat) after 60s -> should NOT write
        val smallMove = LatLngPoint(-6.208500, 106.845600)
        assertTrue(haversineMeters(origin, smallMove) < 50.0)
        assertFalse(
            shouldWriteLocation(
                lastWrittenPoint = origin,
                lastWrittenAtMillis = t0,
                newPoint = smallMove,
                nowMillis = t0 + 60_000L,
            ),
        )

        // Exactly at 2 minutes (120_000 ms) at same position -> still NOT > 2 min
        assertFalse(
            shouldWriteLocation(
                lastWrittenPoint = origin,
                lastWrittenAtMillis = t0,
                newPoint = origin,
                nowMillis = t0 + LOCATION_MAX_WRITE_INTERVAL_MS,
            ),
        )

        // Strictly > 2 minutes (120_001 ms) even if stationary -> writes
        assertTrue(
            shouldWriteLocation(
                lastWrittenPoint = origin,
                lastWrittenAtMillis = t0,
                newPoint = origin,
                nowMillis = t0 + LOCATION_MAX_WRITE_INTERVAL_MS + 1L,
            ),
        )

        // Moved ~78 m north (0.0007 deg lat) after only 10s -> writes (> 50 m)
        val largeMove = LatLngPoint(-6.208100, 106.845600)
        assertTrue(haversineMeters(origin, largeMove) > 50.0)
        assertTrue(
            shouldWriteLocation(
                lastWrittenPoint = origin,
                lastWrittenAtMillis = t0,
                newPoint = largeMove,
                nowMillis = t0 + 10_000L,
            ),
        )
    }

    @Test
    fun preparePointForPrecision_roundsInApproxModeAndIsIdempotent() {
        val rawLat = -6.208834
        val rawLng = 106.845678

        val exact = preparePointForPrecision(rawLat, rawLng, LocationPrecision.EXACT)
        assertEquals(rawLat, exact.lat, 0.0)
        assertEquals(rawLng, exact.lng, 0.0)

        val approx = preparePointForPrecision(rawLat, rawLng, LocationPrecision.APPROX)
        assertEquals(approximate(rawLat, rawLng), approx)
        // Applying approximate twice must not drift
        assertEquals(approx, approximate(approx.lat, approx.lng))
    }

    @Test
    fun resolveLocationPermissionState_handlesFirstAskDeniedRationaleAndPermanentDenial() {
        assertEquals(
            LocationPermissionState.Granted,
            resolveLocationPermissionState(
                hasLocationPermission = true,
                hasAskedBefore = false,
                shouldShowRationale = false,
            ),
        )
        assertEquals(
            LocationPermissionState.Granted,
            resolveLocationPermissionState(
                hasLocationPermission = true,
                hasAskedBefore = true,
                shouldShowRationale = false,
            ),
        )
        assertEquals(
            LocationPermissionState.CanAsk,
            resolveLocationPermissionState(
                hasLocationPermission = false,
                hasAskedBefore = false,
                shouldShowRationale = false,
            ),
        )
        assertEquals(
            LocationPermissionState.CanAsk,
            resolveLocationPermissionState(
                hasLocationPermission = false,
                hasAskedBefore = true,
                shouldShowRationale = true,
            ),
        )
        assertEquals(
            LocationPermissionState.PermanentlyDenied,
            resolveLocationPermissionState(
                hasLocationPermission = false,
                hasAskedBefore = true,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun resolveLocationSharingStatus_mapsActivePausedAndOffStates() {
        assertEquals(
            LocationSharingStatus.OFF,
            resolveLocationSharingStatus(
                enabled = false,
                paused = false,
                hasPermission = true,
                locationServicesEnabled = true,
            ),
        )
        assertEquals("Mati", LocationSharingStatus.OFF.label)

        assertEquals(
            LocationSharingStatus.PAUSED,
            resolveLocationSharingStatus(
                enabled = true,
                paused = true,
                hasPermission = true,
                locationServicesEnabled = true,
            ),
        )
        assertEquals(
            LocationSharingStatus.PAUSED,
            resolveLocationSharingStatus(
                enabled = true,
                paused = false,
                hasPermission = false,
                locationServicesEnabled = true,
            ),
        )
        assertEquals(
            LocationSharingStatus.PAUSED,
            resolveLocationSharingStatus(
                enabled = true,
                paused = false,
                hasPermission = true,
                locationServicesEnabled = false,
            ),
        )
        assertEquals("Dijeda", LocationSharingStatus.PAUSED.label)

        assertEquals(
            LocationSharingStatus.ACTIVE,
            resolveLocationSharingStatus(
                enabled = true,
                paused = false,
                hasPermission = true,
                locationServicesEnabled = true,
                hasPartner = true,
                hasConsentForPartner = true,
            ),
        )
        assertEquals("Sedang dibagikan", LocationSharingStatus.ACTIVE.label)

        assertEquals(
            LocationSharingStatus.PAUSED,
            resolveLocationSharingStatus(
                enabled = true,
                paused = false,
                hasPermission = true,
                locationServicesEnabled = true,
                hasPartner = false,
                hasConsentForPartner = true,
            ),
        )
        assertEquals(
            LocationSharingStatus.PAUSED,
            resolveLocationSharingStatus(
                enabled = true,
                paused = false,
                hasPermission = true,
                locationServicesEnabled = true,
                hasPartner = true,
                hasConsentForPartner = false,
            ),
        )
    }

    @Test
    fun isLocationFixFresh_requiresFixStrictlyUnderTwoMinutesOld() {
        val nowNanos = 500_000_000_000L

        assertTrue(isLocationFixFresh(nowNanos, nowNanos))
        assertTrue(isLocationFixFresh(nowNanos - (MAX_LOCATION_FIX_AGE_NANOS - 1L), nowNanos))
        assertFalse(isLocationFixFresh(nowNanos - MAX_LOCATION_FIX_AGE_NANOS, nowNanos))
        assertFalse(isLocationFixFresh(nowNanos - (MAX_LOCATION_FIX_AGE_NANOS + 5_000_000_000L), nowNanos))
        assertFalse(isLocationFixFresh(0L, nowNanos))
        assertFalse(isLocationFixFresh(nowNanos + 1_000_000L, nowNanos))
    }

    @Test
    fun shouldSeedLastLocation_requiresFreshFixAndAccuracyUpTo1000Meters() {
        val nowNanos = 500_000_000_000L
        val freshTime = nowNanos - 30_000_000_000L
        val staleTime = nowNanos - MAX_LOCATION_FIX_AGE_NANOS

        assertTrue(
            shouldSeedLastLocation(
                locationElapsedRealtimeNanos = freshTime,
                nowElapsedRealtimeNanos = nowNanos,
                hasAccuracy = true,
                accuracyMeters = 50f,
            ),
        )
        assertTrue(
            shouldSeedLastLocation(
                locationElapsedRealtimeNanos = freshTime,
                nowElapsedRealtimeNanos = nowNanos,
                hasAccuracy = true,
                accuracyMeters = MAX_SEED_ACCURACY_METERS,
            ),
        )
        assertFalse(
            shouldSeedLastLocation(
                locationElapsedRealtimeNanos = freshTime,
                nowElapsedRealtimeNanos = nowNanos,
                hasAccuracy = true,
                accuracyMeters = MAX_SEED_ACCURACY_METERS + 1f,
            ),
        )
        assertFalse(
            shouldSeedLastLocation(
                locationElapsedRealtimeNanos = freshTime,
                nowElapsedRealtimeNanos = nowNanos,
                hasAccuracy = false,
                accuracyMeters = 10f,
            ),
        )
        assertFalse(
            shouldSeedLastLocation(
                locationElapsedRealtimeNanos = staleTime,
                nowElapsedRealtimeNanos = nowNanos,
                hasAccuracy = true,
                accuracyMeters = 10f,
            ),
        )
    }

    @Test
    fun hasConsentForCurrentPartner_requiresMatchingNonBlankPartnerUid() {
        assertFalse(hasConsentForCurrentPartner(consentShown = false, consentedPartnerUid = "bob", currentPartnerUid = "bob"))
        assertFalse(hasConsentForCurrentPartner(consentShown = true, consentedPartnerUid = "bob", currentPartnerUid = null))
        assertFalse(hasConsentForCurrentPartner(consentShown = true, consentedPartnerUid = "bob", currentPartnerUid = ""))
        assertFalse(hasConsentForCurrentPartner(consentShown = true, consentedPartnerUid = "bob", currentPartnerUid = "charlie"))
        assertTrue(hasConsentForCurrentPartner(consentShown = true, consentedPartnerUid = "bob", currentPartnerUid = "bob"))
    }
}
