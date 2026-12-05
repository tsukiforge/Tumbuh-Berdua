package com.Tumbuhbersama.location

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.Tumbuhbersama.data.model.LocationConstants

data class DeviceTelemetry(
    val batteryLevel: Int = LocationConstants.BATTERY_LEVEL_UNKNOWN,
    val batteryCharging: Boolean = false,
    val deviceName: String = "",
)

fun formatDeviceModelName(
    manufacturer: String = Build.MANUFACTURER.orEmpty(),
    model: String = Build.MODEL.orEmpty(),
): String {
    val cleanManufacturer = manufacturer.trim()
    val cleanModel = model.trim()
    val combined = when {
        cleanModel.isBlank() && cleanManufacturer.isBlank() -> "Perangkat Android"
        cleanModel.isBlank() -> cleanManufacturer
        cleanManufacturer.isBlank() -> cleanModel
        cleanModel.startsWith(cleanManufacturer, ignoreCase = true) -> cleanModel
        else -> {
            val formattedBrand = cleanManufacturer.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase() else ch.toString()
            }
            "$formattedBrand $cleanModel"
        }
    }
    return combined.take(LocationConstants.MAX_DEVICE_NAME_CHARS)
}

fun readDeviceTelemetry(context: Context): DeviceTelemetry {
    val batteryStatus = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val levelFromIntent = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scaleFromIntent = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val percentFromIntent = if (levelFromIntent >= 0 && scaleFromIntent > 0) {
        ((levelFromIntent * 100f) / scaleFromIntent).toInt().coerceIn(0, 100)
    } else {
        LocationConstants.BATTERY_LEVEL_UNKNOWN
    }

    val batteryManager = runCatching {
        context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    }.getOrNull()
    val percentFromManager = batteryManager
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 1..100 }
        ?: LocationConstants.BATTERY_LEVEL_UNKNOWN

    val batteryLevel = when {
        percentFromIntent in 0..100 -> percentFromIntent
        percentFromManager in 1..100 -> percentFromManager
        else -> LocationConstants.BATTERY_LEVEL_UNKNOWN
    }

    val statusExtra = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = statusExtra == BatteryManager.BATTERY_STATUS_CHARGING ||
        statusExtra == BatteryManager.BATTERY_STATUS_FULL ||
        (batteryStatus == null && batteryManager?.isCharging == true)

    return DeviceTelemetry(
        batteryLevel = batteryLevel,
        batteryCharging = isCharging,
        deviceName = formatDeviceModelName(),
    )
}
