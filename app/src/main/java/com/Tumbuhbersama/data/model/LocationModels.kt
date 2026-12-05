package com.Tumbuhbersama.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object LocationConstants {
    const val LOCATIONS_SUBCOLLECTION = "locations"
    const val MAX_ACCURACY_METERS = 5000.0
    const val STALE_AFTER_MILLIS = 15L * 60L * 1000L
    const val APPROX_GRID_METERS = 500.0
    const val BATTERY_LEVEL_UNKNOWN = -1
    const val MAX_DEVICE_NAME_CHARS = 48
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val METERS_PER_DEGREE_LAT = 111_320.0
    internal const val APPROX_LAT_STEP = APPROX_GRID_METERS / METERS_PER_DEGREE_LAT
    internal const val EARTH_RADIUS = EARTH_RADIUS_METERS
}

enum class LocationPrecision(val id: String) {
    EXACT("exact"),
    APPROX("approx"),
    ;

    companion object {
        fun fromId(id: String?): LocationPrecision =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: EXACT
    }
}

data class LatLngPoint(
    val lat: Double,
    val lng: Double,
)

@Keep
@IgnoreExtraProperties
data class SharedLocation(
    @DocumentId val id: String = "",
    val uid: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val accuracyM: Double = 0.0,
    val precision: String = LocationPrecision.EXACT.id,
    val batteryLevel: Int = LocationConstants.BATTERY_LEVEL_UNKNOWN,
    val batteryCharging: Boolean = false,
    val deviceName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toLatLng(): LatLngPoint = LatLngPoint(lat = lat, lng = lng)

    fun precisionMode(): LocationPrecision = LocationPrecision.fromId(precision)

    fun updatedAtMillis(): Long = updatedAt?.toDate()?.time ?: 0L
}

fun haversineMeters(a: LatLngPoint, b: LatLngPoint): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val sinHalfLat = sin(dLat / 2.0)
    val sinHalfLng = sin(dLng / 2.0)
    val h = sinHalfLat * sinHalfLat +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sinHalfLng * sinHalfLng
    val c = 2.0 * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    return LocationConstants.EARTH_RADIUS * c
}

fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double =
    haversineMeters(LatLngPoint(lat1, lng1), LatLngPoint(lat2, lng2))

fun approximate(lat: Double, lng: Double): LatLngPoint {
    val safeLat = if (lat.isFinite()) lat.coerceIn(-90.0, 90.0) else 0.0
    val safeLng = if (lng.isFinite()) lng.coerceIn(-180.0, 180.0) else 0.0
    val latStep = LocationConstants.APPROX_LAT_STEP
    val approxLat = (round(safeLat / latStep) * latStep).coerceIn(-90.0, 90.0)
    val cosLat = abs(cos(Math.toRadians(approxLat))).coerceAtLeast(0.05)
    val lngStep = latStep / cosLat
    val approxLng = (round(safeLng / lngStep) * lngStep).coerceIn(-180.0, 180.0)
    return LatLngPoint(lat = approxLat, lng = approxLng)
}

fun formatDistance(meters: Double): String {
    val safeMeters = if (!meters.isFinite() || meters < 0.0) 0.0 else meters
    if (safeMeters < 100.0) {
        return "kurang dari 100 m"
    }
    if (safeMeters < 1000.0) {
        val roundedMeters = safeMeters.roundToInt()
        return if (roundedMeters < 1000) "$roundedMeters m" else "1,0 km"
    }
    val tenths = ((safeMeters / 1000.0) * 10.0).roundToInt()
    val wholeKm = tenths / 10
    val decimalKm = tenths % 10
    return "$wholeKm,$decimalKm km"
}

fun relativeTime(
    updatedAtMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): String {
    if (updatedAtMillis <= 0L) return "waktu tidak diketahui"
    val diffMillis = (nowMillis - updatedAtMillis).coerceAtLeast(0L)
    val minutes = diffMillis / 60_000L
    return when {
        minutes < 1L -> "baru saja"
        minutes < 60L -> "$minutes menit lalu"
        minutes < 24L * 60L -> "${minutes / 60L} jam lalu"
        else -> "${minutes / (24L * 60L)} hari lalu"
    }
}

fun relativeTime(
    updatedAt: Timestamp?,
    nowMillis: Long = System.currentTimeMillis(),
): String = relativeTime(updatedAtMillis = updatedAt?.toDate()?.time ?: 0L, nowMillis = nowMillis)

fun isStale(
    updatedAtMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): Boolean {
    if (updatedAtMillis <= 0L) return true
    return (nowMillis - updatedAtMillis) > LocationConstants.STALE_AFTER_MILLIS
}

fun isStale(
    updatedAt: Timestamp?,
    nowMillis: Long = System.currentTimeMillis(),
): Boolean = isStale(updatedAtMillis = updatedAt?.toDate()?.time ?: 0L, nowMillis = nowMillis)
