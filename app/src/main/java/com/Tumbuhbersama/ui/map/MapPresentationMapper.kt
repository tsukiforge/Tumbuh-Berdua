package com.Tumbuhbersama.ui.map

import com.Tumbuhbersama.data.model.LatLngPoint
import com.Tumbuhbersama.data.model.LocationPrecision
import com.Tumbuhbersama.data.model.SharedLocation
import com.Tumbuhbersama.data.model.formatDistance
import com.Tumbuhbersama.data.model.haversineMeters
import com.Tumbuhbersama.data.model.isStale
import com.Tumbuhbersama.data.model.relativeTime
import kotlin.math.roundToInt

data class MapHeaderPresentation(
    val distanceText: String?,
    val partnerStatusText: String,
    val showSettingsHint: Boolean,
    val settingsHintText: String?,
    val isPartnerStale: Boolean,
    val canShowPartnerMarker: Boolean,
)

/**
 * Pure presentation mapper for the Peta Kita top card and partner marker states.
 */
fun mapToMapHeaderPresentation(
    hasPartnerInRoom: Boolean,
    partnerName: String,
    partnerLocation: SharedLocation?,
    myPoint: LatLngPoint?,
    mySharingActive: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
): MapHeaderPresentation {
    val displayName = partnerName.trim().ifBlank { "Pasangan" }
    val showSettingsHint = !mySharingActive
    val settingsHintText = if (showSettingsHint) {
        "Nyalakan berbagi lokasi untuk melihat jarak"
    } else {
        null
    }

    if (!hasPartnerInRoom || partnerLocation == null) {
        return MapHeaderPresentation(
            distanceText = null,
            partnerStatusText = "Pasangan belum membagikan lokasi",
            showSettingsHint = showSettingsHint,
            settingsHintText = settingsHintText,
            isPartnerStale = false,
            canShowPartnerMarker = false,
        )
    }

    val partnerPoint = partnerLocation.toLatLng()
    val distanceText = myPoint?.let { mine ->
        "Jarak kalian: ${formatDistance(haversineMeters(mine, partnerPoint))}"
    }
    val partnerStale = isStale(partnerLocation.updatedAt, nowMillis)
    val relTime = relativeTime(partnerLocation.updatedAt, nowMillis)
    val partnerStatusText = if (partnerStale) {
        "$displayName • terakhir terlihat $relTime"
    } else {
        "$displayName • diperbarui $relTime"
    }

    return MapHeaderPresentation(
        distanceText = distanceText,
        partnerStatusText = partnerStatusText,
        showSettingsHint = showSettingsHint,
        settingsHintText = settingsHintText,
        isPartnerStale = partnerStale,
        canShowPartnerMarker = true,
    )
}

/**
 * Extracts a single uppercase initial character for canvas avatar markers.
 */
fun markerInitial(nickname: String, fallback: String): String {
    val source = nickname.trim().ifBlank { fallback }
    val firstChar = source.firstOrNull() ?: '?'
    return firstChar.uppercaseChar().toString()
}

/**
 * Formats a compact battery badge for map pins and summary chips (e.g. "⚡85%" or "85%").
 */
fun formatBatteryBadge(batteryLevel: Int, batteryCharging: Boolean): String? {
    if (batteryLevel !in 0..100) return null
    return if (batteryCharging) "⚡$batteryLevel%" else "$batteryLevel%"
}

/**
 * Formats full battery status text for the Love8-style detail sheet.
 */
fun formatBatteryStatusText(batteryLevel: Int, batteryCharging: Boolean): String {
    if (batteryLevel !in 0..100) return "Tidak tersedia"
    return if (batteryCharging) "$batteryLevel% • Mengisi daya" else "$batteryLevel%"
}

/**
 * Formats a fallback-safe device model label.
 */
fun formatDeviceDisplayName(deviceName: String): String =
    deviceName.trim().ifBlank { "Perangkat tidak diketahui" }

/**
 * Formats sharing precision & accuracy info for the marker detail sheet.
 */
fun formatPrecisionSummary(
    precision: String,
    accuracyM: Double,
    isLocalOnly: Boolean,
): String {
    if (isLocalOnly) {
        return "Hanya di perangkatmu (berbagi mati)"
    }
    return when (LocationPrecision.fromId(precision)) {
        LocationPrecision.APPROX -> "Perkiraan (±500 m)"
        LocationPrecision.EXACT -> {
            val acc = if (accuracyM.isFinite() && accuracyM > 0.0) {
                accuracyM.roundToInt().coerceAtLeast(1)
            } else {
                null
            }
            if (acc != null) "Tepat (±$acc m)" else "Tepat"
        }
    }
}
