package com.Tumbuhbersama.ui.map

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

fun formatRoundedCoordinates(lat: Double, lng: Double): String =
    String.format(Locale.US, "%.4f, %.4f", lat, lng)

private fun formatUriCoord(value: Double): String =
    String.format(Locale.US, "%.5f", value)

fun buildNavigationIntent(lat: Double, lng: Double): Intent {
    val latStr = formatUriCoord(lat)
    val lngStr = formatUriCoord(lng)
    return Intent(
        Intent.ACTION_VIEW,
        Uri.parse("google.navigation:q=$latStr,$lngStr&mode=d"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

fun buildNavigationFallbackIntent(lat: Double, lng: Double): Intent {
    val latStr = formatUriCoord(lat)
    val lngStr = formatUriCoord(lng)
    return Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latStr,$lngStr"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

fun buildViewInMapsIntent(lat: Double, lng: Double, label: String): Intent {
    val latStr = formatUriCoord(lat)
    val lngStr = formatUriCoord(lng)
    val cleanLabel = label.trim().ifBlank { "Pasangan" }
    val encodedLabel = Uri.encode(cleanLabel)
    return Intent(
        Intent.ACTION_VIEW,
        Uri.parse("geo:$latStr,$lngStr?q=$latStr,$lngStr($encodedLabel)"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

internal fun tryStartActivity(context: Context, intent: Intent): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

fun launchNavigationWithFallback(
    context: Context,
    lat: Double,
    lng: Double,
    launcher: (Context, Intent) -> Boolean = ::tryStartActivity,
): Boolean {
    val primary = buildNavigationIntent(lat, lng)
    if (launcher(context, primary)) return true
    val fallback = buildNavigationFallbackIntent(lat, lng)
    return launcher(context, fallback)
}

fun launchViewInMaps(
    context: Context,
    lat: Double,
    lng: Double,
    label: String,
    launcher: (Context, Intent) -> Boolean = ::tryStartActivity,
): Boolean {
    val intent = buildViewInMapsIntent(lat, lng, label)
    return launcher(context, intent)
}

fun copyCoordinatesToClipboard(context: Context, lat: Double, lng: Double): String {
    val formatted = formatRoundedCoordinates(lat, lng)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Koordinat Pasangan", formatted))
    return formatted
}
