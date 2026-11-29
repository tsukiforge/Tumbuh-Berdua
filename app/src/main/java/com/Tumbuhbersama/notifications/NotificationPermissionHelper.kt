package com.Tumbuhbersama.notifications

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat

enum class NotificationPermissionState {
    Granted,
    CanAsk,
    PermanentlyDenied,
}

/**
 * Pure permission state resolver combining OS permission grant, prior prompt flag,
 * and Android rationale state.
 */
fun resolveNotificationPermissionState(
    sdkInt: Int,
    hasPermission: Boolean,
    hasAskedBefore: Boolean,
    shouldShowRationale: Boolean,
): NotificationPermissionState {
    if (sdkInt < Build.VERSION_CODES.TIRAMISU || hasPermission) {
        return NotificationPermissionState.Granted
    }
    return when {
        shouldShowRationale -> NotificationPermissionState.CanAsk
        !hasAskedBefore -> NotificationPermissionState.CanAsk
        else -> NotificationPermissionState.PermanentlyDenied
    }
}

fun shouldOpenAppNotificationSettings(
    permissionState: NotificationPermissionState,
    areNotificationsEnabled: Boolean,
): Boolean = permissionState == NotificationPermissionState.PermanentlyDenied || !areNotificationsEnabled

fun computeNotificationPermissionState(
    context: Context,
    hasAskedBefore: Boolean,
): NotificationPermissionState {
    val hasPermission = NotificationDispatcher.hasNotificationPermission(context)
    val activity = context.findActivity()
    val shouldShowRationale = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null
    ) {
        ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    } else {
        false
    }
    return resolveNotificationPermissionState(
        sdkInt = Build.VERSION.SDK_INT,
        hasPermission = hasPermission,
        hasAskedBefore = hasAskedBefore,
        shouldShowRationale = shouldShowRationale,
    )
}

fun openAppNotificationSettings(context: Context) {
    val notificationIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(notificationIntent) }.isSuccess
    if (!opened) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}

fun openChatChannelNotificationSettings(context: Context) {
    val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, NotificationDispatcher.CHAT_CHANNEL_ID)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(channelIntent) }.isSuccess
    if (!opened) {
        openAppNotificationSettings(context)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
