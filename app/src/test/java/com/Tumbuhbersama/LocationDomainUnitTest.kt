package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.approximate
import com.Tumbuhbersama.data.model.formatDistance
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.data.model.isStale
import com.Tumbuhbersama.data.model.relativeTime
import com.google.firebase.Timestamp
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationDomainUnitTest {

    @Test
    fun haversineMeters_matchesKnownCityPairsAndIdenticalPoints() {
        val jakarta = LatLngPoint(-6.2088, 106.8456)
        val bandung = LatLngPoint(-6.9175, 107.6191)
        val jakartaToBandung = haversineMeters(jakarta, bandung)
        assertTrue(
            "Expected Jakarta-Bandung ~116 km, got $jakartaToBandung",
            jakartaToBandung in 115_000.0..118_000.0,
        )

        val singapore = LatLngPoint(1.3521, 103.8198)
        val kualaLumpur = LatLngPoint(3.1390, 101.6869)
        val sgToKl = haversineMeters(singapore, kualaLumpur)
        assertTrue(
            "Expected SG-KL ~309.3 km, got $sgToKl",
            sgToKl in 308_000.0..311_000.0,
        )

        assertEquals(0.0, haversineMeters(jakarta, jakarta), 0.001)
    }

    @Test
    fun approximate_snapsNearbyPointsWithinRoughly500mGridAndStaysInBounds() {
        val center = LatLngPoint(-6.2088, 106.8456)
        val shifted = LatLngPoint(-6.2089, 106.8457)

        val approxCenter = approximate(center.lat, center.lng)
        val approxShifted = approximate(shifted.lat, shifted.lng)

        assertEquals(approxCenter, approxShifted)
        val shiftError = haversineMeters(center, approxCenter)
        assertTrue(
            "Expected <= ~360 m snapping offset, got $shiftError",
            shiftError <= 400.0,
        )

        val farPoint = LatLngPoint(-6.2200, 106.8550)
        val approxFar = approximate(farPoint.lat, farPoint.lng)
        assertTrue(haversineMeters(approxCenter, approxFar) > 1000.0)

        val northPoleEdge = approximate(90.0, 180.0)
        assertTrue(northPoleEdge.lat in -90.0..90.0)
        assertTrue(northPoleEdge.lng in -180.0..180.0)

        val southWestEdge = approximate(-90.0, -180.0)
        assertTrue(southWestEdge.lat in -90.0..90.0)
        assertTrue(southWestEdge.lng in -180.0..180.0)
    }

    @Test
    fun formatDistance_usesIndonesianUnitsAndDecimalCommaRegardlessOfLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("kurang dari 100 m", formatDistance(0.0))
            assertEquals("kurang dari 100 m", formatDistance(45.2))
            assertEquals("kurang dari 100 m", formatDistance(99.9))
            assertEquals("100 m", formatDistance(100.0))
            assertEquals("350 m", formatDistance(350.4))
            assertEquals("999 m", formatDistance(999.2))
            assertEquals("1,0 km", formatDistance(999.7))
            assertEquals("2,4 km", formatDistance(2420.0))
            assertEquals("12,5 km", formatDistance(12_540.0))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun relativeTime_formatsIndonesianRelativeLabels() {
        val now = 1_700_000_000_000L
        assertEquals("baru saja", relativeTime(now - 25_000L, now))
        assertEquals("3 menit lalu", relativeTime(now - 3 * 60_000L, now))
        assertEquals("59 menit lalu", relativeTime(now - 59 * 60_000L, now))
        assertEquals("2 jam lalu", relativeTime(now - 2 * 3_600_000L, now))
        assertEquals("2 hari lalu", relativeTime(Timestamp(Date(now - 48 * 3_600_000L)), now))
    }

    @Test
    fun relativeTime_and_isStale_agreeWhenUpdatedAtIsNullOrNonPositive() {
        val now = 1_700_000_000_000L
        assertEquals("waktu tidak diketahui", relativeTime(null, now))
        assertEquals("waktu tidak diketahui", relativeTime(0L, now))
        assertEquals("waktu tidak diketahui", relativeTime(-500L, now))
        assertTrue(isStale(null, now))
        assertTrue(isStale(0L, now))
        assertTrue(isStale(-500L, now))
    }

    @Test
    fun isStale_turnsTrueStrictlyAfterFifteenMinutes() {
        val now = 1_700_000_000_000L
        val fifteenMinutesMs = 15L * 60L * 1000L

        assertFalse(isStale(now - 10 * 60_000L, now))
        assertFalse(isStale(now - fifteenMinutesMs, now))
        assertTrue(isStale(now - fifteenMinutesMs - 1L, now))
        assertTrue(isStale(Timestamp(Date(now - 20 * 60_000L)), now))
    }

    @Test
    fun locationPrecision_mapsIdsSafely() {
        assertEquals(LocationPrecision.EXACT, LocationPrecision.fromId("exact"))
        assertEquals(LocationPrecision.APPROX, LocationPrecision.fromId("approx"))
        assertEquals(LocationPrecision.EXACT, LocationPrecision.fromId(null))
        assertEquals(LocationPrecision.EXACT, LocationPrecision.fromId("unknown"))
    }
}
