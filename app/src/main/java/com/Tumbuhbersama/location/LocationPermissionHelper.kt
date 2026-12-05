package com.Tumbuhbersama.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

enum class LocationPermissionState {
    Granted,
    CanAsk,
    PermanentlyDenied,
}

enum class LocationSharingStatus(val label: String) {
    ACTIVE("Sedang dibagikan"),
    PAUSED("Dijeda"),
    OFF("Mati"),
}

val LOCATION_RUNTIME_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * Pure permission state resolver combining OS location grant, prior prompt flag,
 * and Android rationale state.
 */
fun resolveLocationPermissionState(
    hasLocationPermission: Boolean,
    hasAskedBefore: Boolean,
    shouldShowRationale: Boolean,
): LocationPermissionState {
    if (hasLocationPermission) {
        return LocationPermissionState.Granted
    }
    return when {
        shouldShowRationale -> LocationPermissionState.CanAsk
        !hasAskedBefore -> LocationPermissionState.CanAsk
        else -> LocationPermissionState.PermanentlyDenied
    }
}

fun hasConsentForCurrentPartner(
    consentShown: Boolean,
    consentedPartnerUid: String,
    currentPartnerUid: String?,
): Boolean {
    val cleanPartner = currentPartnerUid.orEmpty().trim()
    if (!consentShown || cleanPartner.isEmpty()) return false
    return consentedPartnerUid.trim() == cleanPartner
}

fun resolveLocationSharingStatus(
    enabled: Boolean,
    paused: Boolean,
    hasPermission: Boolean,
    locationServicesEnabled: Boolean,
    hasPartner: Boolean = true,
    hasConsentForPartner: Boolean = true,
): LocationSharingStatus = when {
    !enabled -> LocationSharingStatus.OFF
    !hasPartner || !hasConsentForPartner || paused || !hasPermission || !locationServicesEnabled ->
        LocationSharingStatus.PAUSED
    else -> LocationSharingStatus.ACTIVE
}

fun hasFineLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

fun hasCoarseLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

fun hasAnyLocationPermission(context: Context): Boolean =
    hasFineLocationPermission(context) || hasCoarseLocationPermission(context)

fun isLocationServicesEnabled(context: Context): Boolean {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return false
    return runCatching { LocationManagerCompat.isLocationEnabled(locationManager) }
        .getOrDefault(false)
}

fun computeLocationPermissionState(
    context: Context,
    hasAskedBefore: Boolean,
): LocationPermissionState {
    val hasPermission = hasAnyLocationPermission(context)
    val activity = context.findActivity()
    val shouldShowRationale = if (activity != null) {
        ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) || ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    } else {
        false
    }
    return resolveLocationPermissionState(
        hasLocationPermission = hasPermission,
        hasAskedBefore = hasAskedBefore,
        shouldShowRationale = shouldShowRationale,
    )
}

fun openAppDetailsSettings(context: Context) {
    val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(detailsIntent) }
}

fun openLocationSettings(context: Context) {
    val locationIntent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(locationIntent) }.isSuccess
    if (!opened) {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
