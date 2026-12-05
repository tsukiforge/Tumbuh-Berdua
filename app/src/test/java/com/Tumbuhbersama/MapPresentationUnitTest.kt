package com.Tumbuhbersama

import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.location.formatDeviceModelName
import com.Tumbuhbersama.ui.map.formatBatteryBadge
import com.Tumbuhbersama.ui.map.formatBatteryStatusText
import com.Tumbuhbersama.ui.map.formatDeviceDisplayName
import com.Tumbuhbersama.ui.map.formatPrecisionSummary
import com.Tumbuhbersama.ui.map.mapToMapHeaderPresentation
import com.Tumbuhbersama.ui.map.markerInitial
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class MapPresentationUnitTest {

    @Test
    fun header_whenBothFreshAndSharingActive_showsDistanceAndRecentUpdateWithoutHint() {
        val now = 1_700_000_000_000L
        val myPoint = LatLngPoint(-6.2088, 106.8456)
        // Offset ~2.4 km northeast so distance formats as "2,4 km"
        val partnerPoint = LatLngPoint(-6.1930, 106.8608)
        val distanceMeters = haversineMeters(myPoint, partnerPoint)
        assertTrue("Expected ~2.4 km, got $distanceMeters", distanceMeters in 2_350.0..2_450.0)

        val partnerLocation = SharedLocation(
            uid = "partner-uid",
            lat = partnerPoint.lat,
            lng = partnerPoint.lng,
            accuracyM = 12.0,
            precision = LocationPrecision.EXACT.id,
            updatedAt = Timestamp(Date(now - 3 * 60_000L)),
        )

        val presentation = mapToMapHeaderPresentation(
            hasPartnerInRoom = true,
            partnerName = "Rani",
            partnerLocation = partnerLocation,
            myPoint = myPoint,
            mySharingActive = true,
            nowMillis = now,
        )

        assertEquals("Jarak kalian: 2,4 km", presentation.distanceText)
        assertEquals("Rani • diperbarui 3 menit lalu", presentation.partnerStatusText)
        assertFalse(presentation.showSettingsHint)
        assertNull(presentation.settingsHintText)
        assertFalse(presentation.isPartnerStale)
        assertTrue(presentation.canShowPartnerMarker)
    }

    @Test
    fun header_whenPartnerIsStale_marksStaleAndShowsLastSeenText() {
        val now = 1_700_000_000_000L
        val partnerLocation = SharedLocation(
            uid = "partner-uid",
            lat = -6.2000,
            lng = 106.8500,
            accuracyM = 20.0,
            precision = LocationPrecision.APPROX.id,
            updatedAt = Timestamp(Date(now - 3L * 3_600_000L)),
        )

        val presentation = mapToMapHeaderPresentation(
            hasPartnerInRoom = true,
            partnerName = "  Rani  ",
            partnerLocation = partnerLocation,
            myPoint = null,
            mySharingActive = false,
            nowMillis = now,
        )

        assertNull(presentation.distanceText)
        assertEquals("Rani • terakhir terlihat 3 jam lalu", presentation.partnerStatusText)
        assertTrue(presentation.showSettingsHint)
        assertEquals(
            "Nyalakan berbagi lokasi untuk melihat jarak",
            presentation.settingsHintText,
        )
        assertTrue(presentation.isPartnerStale)
        assertTrue(presentation.canShowPartnerMarker)
    }

    @Test
    fun header_whenMySharingOffButLocalPointExists_keepsHintAndComputesDistance() {
        val now = 1_700_000_000_000L
        val myPoint = LatLngPoint(-6.2088, 106.8456)
        val partnerLocation = SharedLocation(
            uid = "partner-uid",
            lat = -6.2089,
            lng = 106.8457,
            accuracyM = 15.0,
            precision = LocationPrecision.EXACT.id,
            updatedAt = Timestamp(Date(now - 20_000L)),
        )

        val presentation = mapToMapHeaderPresentation(
            hasPartnerInRoom = true,
            partnerName = "Bima",
            partnerLocation = partnerLocation,
            myPoint = myPoint,
            mySharingActive = false,
            nowMillis = now,
        )

        assertEquals("Jarak kalian: kurang dari 100 m", presentation.distanceText)
        assertEquals("Bima • diperbarui baru saja", presentation.partnerStatusText)
        assertTrue(presentation.showSettingsHint)
        assertEquals(
            "Nyalakan berbagi lokasi untuk melihat jarak",
            presentation.settingsHintText,
        )
        assertFalse(presentation.isPartnerStale)
        assertTrue(presentation.canShowPartnerMarker)
    }

    @Test
    fun header_whenPartnerNotSharingOrRoomNotTwoMembers_hidesMarkerAndDistance() {
        val now = 1_700_000_000_000L
        val noDoc = mapToMapHeaderPresentation(
            hasPartnerInRoom = true,
            partnerName = "Rani",
            partnerLocation = null,
            myPoint = LatLngPoint(-6.2, 106.8),
            mySharingActive = true,
            nowMillis = now,
        )
        assertNull(noDoc.distanceText)
        assertEquals("Pasangan belum membagikan lokasi", noDoc.partnerStatusText)
        assertFalse(noDoc.canShowPartnerMarker)
        assertFalse(noDoc.isPartnerStale)
        assertFalse(noDoc.showSettingsHint)

        val soloRoomWithDoc = mapToMapHeaderPresentation(
            hasPartnerInRoom = false,
            partnerName = "",
            partnerLocation = SharedLocation(
                uid = "orphan",
                lat = -6.2,
                lng = 106.8,
                accuracyM = 10.0,
                precision = LocationPrecision.EXACT.id,
                updatedAt = Timestamp(Date(now - 10_000L)),
            ),
            myPoint = LatLngPoint(-6.2, 106.8),
            mySharingActive = false,
            nowMillis = now,
        )
        assertNull(soloRoomWithDoc.distanceText)
        assertEquals("Pasangan belum membagikan lokasi", soloRoomWithDoc.partnerStatusText)
        assertFalse(soloRoomWithDoc.canShowPartnerMarker)
        assertTrue(soloRoomWithDoc.showSettingsHint)
    }

    @Test
    fun markerInitial_extractsUppercaseInitialOrFallback() {
        assertEquals("R", markerInitial("  rani", "P"))
        assertEquals("P", markerInitial("   ", "p"))
        assertEquals("?", markerInitial("", ""))
    }

    @Test
    fun love8BatteryAndDeviceFormatters_formatCleanly() {
        assertEquals("⚡86%", formatBatteryBadge(86, batteryCharging = true))
        assertEquals("42%", formatBatteryBadge(42, batteryCharging = false))
        assertNull(formatBatteryBadge(-1, batteryCharging = false))

        assertEquals("86% • Mengisi daya", formatBatteryStatusText(86, batteryCharging = true))
        assertEquals("42%", formatBatteryStatusText(42, batteryCharging = false))
        assertEquals("Tidak tersedia", formatBatteryStatusText(-1, batteryCharging = true))

        assertEquals("Samsung Galaxy S25", formatDeviceDisplayName("  Samsung Galaxy S25  "))
        assertEquals("Perangkat tidak diketahui", formatDeviceDisplayName("   "))

        assertEquals("Samsung Galaxy S25", formatDeviceModelName("samsung", "Galaxy S25"))
        assertEquals("Google Pixel 8", formatDeviceModelName("Google", "Google Pixel 8"))
        assertEquals("Samsung SM-S931B", formatDeviceModelName("samsung", "SM-S931B"))
        assertEquals("Perangkat Android", formatDeviceModelName("", ""))

        assertEquals("Hanya di perangkatmu (berbagi mati)", formatPrecisionSummary("exact", 15.0, isLocalOnly = true))
        assertEquals("Perkiraan (±500 m)", formatPrecisionSummary("approx", 500.0, isLocalOnly = false))
        assertEquals("Tepat (±12 m)", formatPrecisionSummary("exact", 12.4, isLocalOnly = false))
    }
}
